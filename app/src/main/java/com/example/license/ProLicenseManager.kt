package com.example.license

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.HttpsURLConnection

data class ProLicenseState(
    val isPro: Boolean = false,
    val isVerifying: Boolean = false,
    val isConfigured: Boolean = false,
    val checkoutUrl: String = "",
    val emailMasked: String = "",
    val keyMasked: String = "",
    val lastVerifiedMs: Long = 0L,
    val feedbackMessage: String? = null,
    val feedbackIsError: Boolean = false
)

/**
 * Manages closed-license verification for StockRender Pro via the official Gumroad License Key API.
 * Verified license records are encrypted on-device with Android Keystore (AES-256-GCM) and
 * excluded from cloud backup/device transfer. No hardcoded bypass keys are permitted.
 */
class ProLicenseManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val productId: String = runCatching { BuildConfig.GUMROAD_PRODUCT_ID.trim() }
        .getOrDefault("")
    private val checkoutUrl: String = runCatching { BuildConfig.GUMROAD_CHECKOUT_URL.trim() }
        .getOrDefault("")
        .takeIf { it.startsWith("https://", ignoreCase = true) }
        .orEmpty()
    private val licenseApiUrl: String = runCatching { BuildConfig.LICENSE_API_URL.trim().trimEnd('/') }
        .getOrDefault("")
        .takeIf { it.startsWith("https://", ignoreCase = true) }
        .orEmpty()
    private val deviceId: String by lazy {
        prefs.getString(KEY_DEVICE_ID, null)?.takeIf { it.length in 16..128 }
            ?: java.util.UUID.randomUUID().toString().also { prefs.edit().putString(KEY_DEVICE_ID, it).apply() }
    }

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<ProLicenseState> = _state.asStateFlow()

    val isPro: Boolean
        get() = _state.value.isPro

    private fun loadInitialState(): ProLicenseState {
        val record = readEncryptedRecord()
        val now = System.currentTimeMillis()
        val configured = productId.isNotBlank() && licenseApiUrl.isNotBlank()
        val validOffline = configured && record != null &&
            record.productId == productId && record.licenseKey.isNotBlank() &&
            record.deviceId == deviceId &&
            verifyEntitlement(record.entitlement, record.licenseKey, record.deviceId)
                ?.optLong("expiresAt", 0L)?.let { it > now / 1000L } == true

        return ProLicenseState(
            isPro = validOffline,
            isConfigured = configured,
            checkoutUrl = checkoutUrl,
            emailMasked = record?.emailMasked.orEmpty(),
            keyMasked = if (record != null) maskKey(record.licenseKey) else "",
            lastVerifiedMs = record?.verifiedAtMs ?: 0L
        )
    }

    fun clearFeedback() {
        _state.update { it.copy(feedbackMessage = null, feedbackIsError = false) }
    }

    suspend fun activateLicense(rawKey: String): Boolean {
        val cleanedKey = rawKey.trim()
        if (productId.isBlank()) {
            _state.update {
                it.copy(
                    feedbackMessage = "Konfigurasi lisensi belum lengkap. Isi GUMROAD_PRODUCT_ID dan LICENSE_API_URL saat build APK.",
                    feedbackIsError = true
                )
            }
            return false
        }
        if (cleanedKey.length < 8 || cleanedKey.length > 128 ||
            cleanedKey.any { it.isISOControl() || it.isWhitespace() }
        ) {
            _state.update {
                it.copy(
                    feedbackMessage = "Format kode lisensi tidak valid.",
                    feedbackIsError = true
                )
            }
            return false
        }

        _state.update {
            it.copy(isVerifying = true, feedbackMessage = null, feedbackIsError = false)
        }

        val outcome = withContext(Dispatchers.IO) {
            runCatching {
                val response = postLicenseRequest("/activate", cleanedKey, deviceId)
                val token = response.getString("entitlement")
                val payload = verifyEntitlement(token, cleanedKey, deviceId)
                    ?: throw LicenseRevokedException("Tanda tangan lisensi dari server tidak valid.")
                val expiry = payload.optLong("expiresAt", 0L)
                if (expiry <= System.currentTimeMillis() / 1000L) throw LicenseRevokedException("Entitlement sudah kedaluwarsa.")
                ActivatedLicense(token, response.optString("emailMasked", ""), expiry)
            }
        }

        return outcome.fold(
            onSuccess = { verified ->
                val saved = saveEncryptedRecord(
                    StoredLicenseRecord(
                        licenseKey = cleanedKey,
                        productId = productId,
                        emailMasked = verified.emailMasked,
                        verifiedAtMs = System.currentTimeMillis(),
                        deviceId = deviceId,
                        entitlement = verified.entitlement,
                        expiresAtSec = verified.expiresAtSec
                    )
                )
                if (saved.isSuccess) {
                    _state.update {
                        it.copy(
                            isPro = true,
                            isVerifying = false,
                            emailMasked = verified.emailMasked,
                            keyMasked = maskKey(cleanedKey),
                            lastVerifiedMs = System.currentTimeMillis(),
                            feedbackMessage = "StockRender Pro berhasil diaktifkan!",
                            feedbackIsError = false
                        )
                    }
                    true
                } else {
                    _state.update {
                        it.copy(
                            isVerifying = false,
                            feedbackMessage = "Lisensi valid, tetapi gagal menyimpan data terenkripsi di perangkat.",
                            feedbackIsError = true
                        )
                    }
                    false
                }
            },
            onFailure = { err ->
                _state.update {
                    it.copy(
                        isVerifying = false,
                        feedbackMessage = err.localizedMessage ?: "Gagal memverifikasi lisensi.",
                        feedbackIsError = true
                    )
                }
                false
            }
        )
    }

    /**
     * Re-validates the stored license in the background without consuming an activation slot.
     * Revokes Pro immediately if Gumroad reports refunded, chargebacked, disputed, or invalid.
     */
    suspend fun revalidateStoredLicense(showFeedback: Boolean = false) {
        val record = readEncryptedRecord() ?: run {
            if (showFeedback) _state.update { it.copy(feedbackMessage = "Belum ada lisensi tersimpan.", feedbackIsError = true) }
            return
        }
        if (productId.isBlank() || licenseApiUrl.isBlank() || record.productId != productId || record.deviceId != deviceId) {
            clearStoredLicense(message = "Lisensi perlu diaktifkan ulang pada konfigurasi backend ini.")
            return
        }
        if (showFeedback) _state.update { it.copy(isVerifying = true, feedbackMessage = null) }
        val outcome = withContext(Dispatchers.IO) {
            runCatching {
                val response = postLicenseRequest("/validate", record.licenseKey, deviceId)
                val token = response.getString("entitlement")
                val payload = verifyEntitlement(token, record.licenseKey, deviceId)
                    ?: throw LicenseRevokedException("Tanda tangan lisensi dari server tidak valid.")
                val expiry = payload.optLong("expiresAt", 0L)
                if (expiry <= System.currentTimeMillis() / 1000L) throw LicenseRevokedException("Entitlement sudah kedaluwarsa.")
                record.copy(emailMasked = response.optString("emailMasked", record.emailMasked),
                    verifiedAtMs = System.currentTimeMillis(), entitlement = token, expiresAtSec = expiry)
            }
        }
        outcome.onSuccess { updated ->
            saveEncryptedRecord(updated)
            _state.update { it.copy(isPro = true, isVerifying = false, emailMasked = updated.emailMasked,
                lastVerifiedMs = updated.verifiedAtMs,
                feedbackMessage = if (showFeedback) "Lisensi Pro masih aktif & terverifikasi." else it.feedbackMessage,
                feedbackIsError = false) }
        }.onFailure { err ->
            if (err is LicenseRevokedException) {
                clearStoredLicense(message = err.localizedMessage ?: "Lisensi Pro sudah tidak aktif.")
            } else {
                val offlineValid = verifyEntitlement(record.entitlement, record.licenseKey, record.deviceId)
                    ?.optLong("expiresAt", 0L)?.let { it > System.currentTimeMillis() / 1000L } == true
                _state.update { it.copy(isPro = offlineValid, isVerifying = false,
                    feedbackMessage = if (showFeedback) {
                        if (offlineValid) "Server tidak dapat dijangkau. Lisensi tetap aktif dalam masa offline 14 hari."
                        else (err.localizedMessage ?: "Lisensi kedaluwarsa atau tidak dapat diverifikasi.")
                    } else it.feedbackMessage, feedbackIsError = showFeedback && !offlineValid) }
            }
        }
    }

    suspend fun deactivateLicense(): Boolean {
        val record = readEncryptedRecord() ?: return true
        _state.update { it.copy(isVerifying = true, feedbackMessage = null, feedbackIsError = false) }
        val result = withContext(Dispatchers.IO) { runCatching { postLicenseRequest("/deactivate", record.licenseKey, record.deviceId) } }
        return result.fold(
            onSuccess = {
                clearStoredLicense(message = "Lisensi dilepas dan slot perangkat berhasil dibebaskan.")
                true
            },
            onFailure = { err ->
                _state.update { it.copy(isVerifying = false,
                    feedbackMessage = "Gagal melepas slot server. Periksa koneksi lalu coba lagi. " + (err.localizedMessage ?: ""),
                    feedbackIsError = true) }
                false
            }
        )
    }

    private fun clearStoredLicense(message: String? = null) {
        prefs.edit().remove(KEY_ENCRYPTED_RECORD).apply()
        _state.update {
            it.copy(
                isPro = false,
                isVerifying = false,
                emailMasked = "",
                keyMasked = "",
                lastVerifiedMs = 0L,
                feedbackMessage = message,
                feedbackIsError = false
            )
        }
    }

    private fun verifyWithGumroad(
        licenseKey: String,
        productId: String,
        incrementUses: Boolean
    ): Result<VerifiedLicense> {
        var connection: HttpsURLConnection? = null
        return try {
            val url = URL(GUMROAD_VERIFY_ENDPOINT)
            connection = (url.openConnection() as HttpsURLConnection).apply {
                requestMethod = "POST"
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                useCaches = false
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
            }

            val encodedProduct = URLEncoder.encode(productId, "UTF-8")
            val encodedKey = URLEncoder.encode(licenseKey, "UTF-8")
            val formBody = "product_id=$encodedProduct&license_key=$encodedKey&increment_uses_count=$incrementUses"
            val bytes = formBody.toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { out ->
                out.write(bytes)
                out.flush()
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                val buffer = CharArray(2048)
                val acc = StringBuilder()
                var total = 0
                while (true) {
                    val read = reader.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_RESPONSE_CHARS) throw IOException("Respons terlalu besar.")
                    acc.append(buffer, 0, read)
                }
                acc.toString()
            }.orEmpty()

            if (code == 404) {
                return Result.failure(LicenseRevokedException("Kode lisensi tidak ditemukan untuk produk ini."))
            }
            if (code !in 200..299) {
                return Result.failure(Exception("Server lisensi mengembalikan HTTP $code. Coba lagi nanti."))
            }

            val json = JSONObject(body)
            val success = json.optBoolean("success", false)
            if (!success) {
                return Result.failure(LicenseRevokedException("Kode lisensi tidak valid atau sudah dinonaktifkan."))
            }
            val purchase = json.optJSONObject("purchase")
                ?: return Result.failure(LicenseRevokedException("Data pembelian lisensi tidak lengkap."))

            if (purchase.optBoolean("refunded", false)) {
                return Result.failure(LicenseRevokedException("Lisensi ini telah di-refund dan tidak lagi aktif."))
            }
            if (purchase.optBoolean("chargebacked", false) || purchase.optBoolean("disputed", false)) {
                return Result.failure(LicenseRevokedException("Lisensi ini sedang dalam sengketa atau dibatalkan."))
            }
            val uses = json.optInt("uses", 0)
            if (incrementUses && uses > MAX_DEVICE_USES_HINT) {
                return Result.failure(LicenseRevokedException("Batas aktivasi perangkat untuk lisensi ini telah tercapai."))
            }

            val email = purchase.optString("email", "").trim()
            Result.success(VerifiedLicense(email = email, uses = uses))
        } catch (_: SocketTimeoutException) {
            Result.failure(Exception("Waktu tunggu habis saat menghubungi server lisensi."))
        } catch (_: UnknownHostException) {
            Result.failure(Exception("Tidak ada koneksi internet untuk memverifikasi lisensi."))
        } catch (_: IOException) {
            Result.failure(Exception("Gagal terhubung ke server lisensi Gumroad."))
        } catch (_: Exception) {
            Result.failure(Exception("Gagal memproses respons dari server lisensi."))
        } finally {
            connection?.disconnect()
        }
    }

    private fun saveEncryptedRecord(record: StoredLicenseRecord): Result<Unit> = runCatching {
        val json = JSONObject()
            .put("licenseKey", record.licenseKey)
            .put("productId", record.productId)
            .put("emailMasked", record.emailMasked)
            .put("verifiedAtMs", record.verifiedAtMs)
            .put("deviceId", record.deviceId)
            .put("entitlement", record.entitlement)
            .put("expiresAtSec", record.expiresAtSec)
            .toString()
            .toByteArray(Charsets.UTF_8)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(json)
        val payload = ByteArray(1 + iv.size + ciphertext.size)
        payload[0] = iv.size.toByte()
        System.arraycopy(iv, 0, payload, 1, iv.size)
        System.arraycopy(ciphertext, 0, payload, 1 + iv.size, ciphertext.size)
        val encoded = Base64.encodeToString(payload, Base64.NO_WRAP)
        prefs.edit().putString(KEY_ENCRYPTED_RECORD, encoded).apply()
    }

    private fun readEncryptedRecord(): StoredLicenseRecord? {
        val encoded = prefs.getString(KEY_ENCRYPTED_RECORD, null) ?: return null
        return runCatching {
            val payload = Base64.decode(encoded, Base64.NO_WRAP)
            if (payload.size < 2) return null
            val ivLen = payload[0].toInt() and 0xFF
            if (ivLen !in 12..16 || payload.size <= 1 + ivLen) return null
            val iv = payload.copyOfRange(1, 1 + ivLen)
            val ciphertext = payload.copyOfRange(1 + ivLen, payload.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val decrypted = String(cipher.doFinal(ciphertext), Charsets.UTF_8)
            val json = JSONObject(decrypted)
            StoredLicenseRecord(
                licenseKey = json.optString("licenseKey", ""),
                productId = json.optString("productId", ""),
                emailMasked = json.optString("emailMasked", ""),
                verifiedAtMs = json.optLong("verifiedAtMs", 0L),
                deviceId = json.optString("deviceId", ""),
                entitlement = json.optString("entitlement", ""),
                expiresAtSec = json.optLong("expiresAtSec", 0L)
            )
        }.getOrNull()
    }

    private fun postLicenseRequest(path: String, licenseKey: String, id: String): JSONObject {
        if (licenseApiUrl.isBlank()) throw IOException("LICENSE_API_URL belum dikonfigurasi.")
        var connection: HttpsURLConnection? = null
        try {
            connection = (URL("$licenseApiUrl$path").openConnection() as HttpsURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                useCaches = false
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
            }
            val body = JSONObject().put("licenseKey", licenseKey).put("deviceId", id)
                .put("deviceName", android.os.Build.MODEL.orEmpty()).toString().toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(body.size)
            connection.outputStream.use { it.write(body) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText().take(MAX_RESPONSE_CHARS) }.orEmpty()
            if (code == 403 || code == 404) throw LicenseRevokedException(
                runCatching { JSONObject(text).optString("error") }.getOrDefault("Lisensi tidak aktif atau perangkat belum terdaftar.")
            )
            if (code !in 200..299) throw IOException("Server lisensi HTTP $code.")
            return JSONObject(text)
        } finally { connection?.disconnect() }
    }

    private fun verifyEntitlement(token: String, licenseKey: String, id: String): JSONObject? = runCatching {
        val parts = token.split(".")
        if (parts.size != 2) return null
        val decoder = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        val payloadBytes = Base64.decode(parts[0], decoder)
        val signature = Base64.decode(parts[1], decoder)
        val pem = LICENSE_PUBLIC_KEY_PEM
            .replace("-----BEGIN PUBLIC KEY-----", "").replace("-----END PUBLIC KEY-----", "").filterNot { it.isWhitespace() }
        val publicBytes = Base64.decode(pem, Base64.DEFAULT)
        val publicKey = java.security.KeyFactory.getInstance("RSA")
            .generatePublic(java.security.spec.X509EncodedKeySpec(publicBytes))
        val verifier = java.security.Signature.getInstance("SHA256withRSA")
        verifier.initVerify(publicKey)
        verifier.update(parts[0].toByteArray(Charsets.US_ASCII))
        if (!verifier.verify(signature)) return null
        val payload = JSONObject(String(payloadBytes, Charsets.UTF_8))
        val expectedHash = java.security.MessageDigest.getInstance("SHA-256")
            .digest(licenseKey.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        if (payload.optInt("v") != 1 || payload.optString("product") != "stockrender-pro" ||
            payload.optString("device") != id || payload.optString("license") != expectedHash ||
            payload.optLong("expiresAt", 0L) <= System.currentTimeMillis() / 1000L
        ) return null
        payload
    }.getOrNull()

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private data class StoredLicenseRecord(
        val licenseKey: String,
        val productId: String,
        val emailMasked: String,
        val verifiedAtMs: Long,
        val deviceId: String,
        val entitlement: String,
        val expiresAtSec: Long
    )

    private data class ActivatedLicense(val entitlement: String, val emailMasked: String, val expiresAtSec: Long)
    private data class VerifiedLicense(val email: String, val uses: Int)

    private class LicenseRevokedException(message: String) : Exception(message)

    companion object {
        const val PREFS_NAME = "stockrender_pro_license"
        private const val KEY_ENCRYPTED_RECORD = "enc_license_v1"
        private const val KEY_ALIAS = "stockrender_pro_license_master_v1"
        private const val KEY_DEVICE_ID = "license_device_id_v1"
        private const val LICENSE_PUBLIC_KEY_PEM = """-----BEGIN PUBLIC KEY-----
MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAvTH6pvFqoQ5xowEGm5Zz
ZAfwJJjSc98imb7oE9NTptB0gnUrKoAifzvcJgFK2d2EHMSaxi/hgCqQsNfqPoU4
A9F9pwAg66/ETbrTcgpiiigu2kGjwy2+myWN8FMjUGqoRNbpWYI3mWfdqVNOO132
9T21obH6j9jcAdhmvA+u212dj3Wl6CvPVM0/ln3TLSJPZ0DWwhmrMg46Mzk3sX6e
WZSCxREaee6I05oqVP98U8zF3m3tRbwqt+HlQhDr3KZgqMJeWI8lWMzq6okWySbz
C/13wINFHk8TXdBsckheli9ztTqo5V89z7N82TlNgvogH3vJLlZyxWGrE8aZ4oYL
rwIDAQAB
-----END PUBLIC KEY-----"""
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val GUMROAD_VERIFY_ENDPOINT = "https://api.gumroad.com/v2/licenses/verify"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 25_000
        private const val MAX_RESPONSE_CHARS = 64 * 1024
        private const val OFFLINE_GRACE_MS = 14L * 24L * 60L * 60L * 1000L

        const val FREE_MAX_BITRATE_MBPS = 35
        const val PRO_MAX_BITRATE_MBPS = 100

        @Volatile
        private var instance: ProLicenseManager? = null

        fun getInstance(context: Context): ProLicenseManager =
            instance ?: synchronized(this) {
                instance ?: ProLicenseManager(context.applicationContext).also { instance = it }
            }

        internal fun maskKey(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.length <= 8) return "••••"
            return "${trimmed.take(4)}••••${trimmed.takeLast(4)}"
        }

        internal fun maskEmail(raw: String): String {
            val at = raw.indexOf('@')
            if (at <= 1) return ""
            val local = raw.substring(0, at)
            val domain = raw.substring(at)
            val prefix = local.take(2)
            return "$prefix•••$domain"
        }
    }
}

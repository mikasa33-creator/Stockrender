package com.example.license

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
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
    val isPcFreeEdition: Boolean = false,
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

    private val isPcFreeEdition: Boolean = runCatching {
        val pm = appContext.packageManager
        detectPcFreeEdition(
            hasPcFeature = pm.hasSystemFeature(PackageManager.FEATURE_PC),
            hasArcFeature = pm.hasSystemFeature("org.chromium.arc") ||
                pm.hasSystemFeature("org.chromium.arc.device_management"),
            hardware = Build.HARDWARE.orEmpty(),
            board = Build.BOARD.orEmpty(),
            product = Build.PRODUCT.orEmpty()
        )
    }.getOrDefault(false)

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<ProLicenseState> = _state.asStateFlow()

    val isPro: Boolean
        get() = _state.value.isPro

    private fun loadInitialState(): ProLicenseState {
        if (isPcFreeEdition) {
            return ProLicenseState(
                isPro = true,
                isPcFreeEdition = true,
                isConfigured = true,
                checkoutUrl = "",
                emailMasked = "Edisi PC • Full Free"
            )
        }
        val record = readEncryptedRecord()
        val now = System.currentTimeMillis()
        val configured = productId.isNotBlank()
        val validOffline = configured &&
            record != null &&
            record.productId == productId &&
            record.licenseKey.isNotBlank() &&
            (now - record.verifiedAtMs) in 0..OFFLINE_GRACE_MS

        return ProLicenseState(
            isPro = validOffline,
            isPcFreeEdition = false,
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
                    feedbackMessage = "ID produk Gumroad belum diatur di build ini. Isi GUMROAD_PRODUCT_ID saat build APK.",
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
            // Step 1: verify without incrementing uses so invalid, refunded, or maxed keys never waste a slot.
            val precheck = verifyWithGumroad(
                licenseKey = cleanedKey,
                productId = productId,
                incrementUses = false,
                enforceMaxUsesBeforeIncrement = true
            )
            if (precheck.isFailure) return@withContext precheck

            // Step 2: valid & under device limit — record this activation on Gumroad.
            verifyWithGumroad(
                licenseKey = cleanedKey,
                productId = productId,
                incrementUses = true,
                enforceMaxUsesBeforeIncrement = false
            )
        }

        return outcome.fold(
            onSuccess = { verified ->
                val now = System.currentTimeMillis()
                val maskedEmail = maskEmail(verified.email)
                val saved = withContext(Dispatchers.IO) {
                    saveEncryptedRecord(
                        StoredLicenseRecord(
                            licenseKey = cleanedKey,
                            productId = productId,
                            emailMasked = maskedEmail,
                            verifiedAtMs = now
                        )
                    )
                }
                if (saved.isSuccess) {
                    _state.update {
                        it.copy(
                            isPro = true,
                            isVerifying = false,
                            emailMasked = maskedEmail,
                            keyMasked = maskKey(cleanedKey),
                            lastVerifiedMs = now,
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
        if (isPcFreeEdition) {
            if (showFeedback) {
                _state.update {
                    it.copy(
                        isPro = true,
                        isPcFreeEdition = true,
                        feedbackMessage = "Mode PC Edition: semua fitur aktif gratis tanpa lisensi.",
                        feedbackIsError = false
                    )
                }
            }
            return
        }
        val record = readEncryptedRecord() ?: run {
            if (showFeedback) {
                _state.update {
                    it.copy(
                        feedbackMessage = "Belum ada lisensi tersimpan.",
                        feedbackIsError = true
                    )
                }
            }
            return
        }
        if (productId.isBlank() || record.productId != productId) {
            clearStoredLicense(
                message = "ID produk berubah di versi ini. Silakan aktifkan ulang lisensi Pro Anda.",
                isError = true
            )
            return
        }

        if (showFeedback) {
            _state.update { it.copy(isVerifying = true, feedbackMessage = null) }
        }

        val outcome = withContext(Dispatchers.IO) {
            verifyWithGumroad(
                licenseKey = record.licenseKey,
                productId = productId,
                incrementUses = false,
                enforceMaxUsesBeforeIncrement = false
            )
        }

        outcome.onSuccess { verified ->
            val now = System.currentTimeMillis()
            val maskedEmail = maskEmail(verified.email).ifBlank { record.emailMasked }
            withContext(Dispatchers.IO) {
                saveEncryptedRecord(
                    record.copy(
                        emailMasked = maskedEmail,
                        verifiedAtMs = now
                    )
                )
            }
            _state.update {
                it.copy(
                    isPro = true,
                    isVerifying = false,
                    emailMasked = maskedEmail,
                    lastVerifiedMs = now,
                    feedbackMessage = if (showFeedback) "Lisensi Pro masih aktif & terverifikasi." else it.feedbackMessage,
                    feedbackIsError = false
                )
            }
        }.onFailure { err ->
            val isExplicitRevocation = err is LicenseRevokedException
            if (isExplicitRevocation) {
                clearStoredLicense(
                    message = err.localizedMessage ?: "Lisensi Pro sudah tidak aktif.",
                    isError = true
                )
            } else if (showFeedback) {
                _state.update {
                    it.copy(
                        isVerifying = false,
                        feedbackMessage = err.localizedMessage ?: "Tidak dapat memeriksa ulang lisensi saat ini.",
                        feedbackIsError = true
                    )
                }
            } else {
                _state.update { it.copy(isVerifying = false) }
            }
        }
    }

    fun deactivateLocalLicense() {
        if (isPcFreeEdition) return
        clearStoredLicense(message = "Lisensi Pro dilepas dari perangkat ini.")
    }

    private fun clearStoredLicense(message: String? = null, isError: Boolean = false) {
        prefs.edit().remove(KEY_ENCRYPTED_RECORD).apply()
        _state.update {
            it.copy(
                isPro = false,
                isVerifying = false,
                emailMasked = "",
                keyMasked = "",
                lastVerifiedMs = 0L,
                feedbackMessage = message,
                feedbackIsError = isError
            )
        }
    }

    private fun verifyWithGumroad(
        licenseKey: String,
        productId: String,
        incrementUses: Boolean,
        enforceMaxUsesBeforeIncrement: Boolean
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

            parseVerifyResponse(
                httpCode = code,
                body = body,
                enforceMaxUsesBeforeIncrement = enforceMaxUsesBeforeIncrement
            )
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
        val committed = prefs.edit().putString(KEY_ENCRYPTED_RECORD, encoded).commit()
        check(committed) { "SharedPreferences commit returned false" }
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
                verifiedAtMs = json.optLong("verifiedAtMs", 0L)
            )
        }.getOrNull()
    }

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
        val verifiedAtMs: Long
    )

    internal data class VerifiedLicense(
        val email: String,
        val uses: Int
    )

    internal class LicenseRevokedException(message: String) : Exception(message)

    companion object {
        const val PREFS_NAME = "stockrender_pro_license"
        private const val KEY_ENCRYPTED_RECORD = "enc_license_v1"
        private const val KEY_ALIAS = "stockrender_pro_license_master_v1"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val GUMROAD_VERIFY_ENDPOINT = "https://api.gumroad.com/v2/licenses/verify"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 25_000
        private const val MAX_RESPONSE_CHARS = 64 * 1024
        private const val OFFLINE_GRACE_MS = 14L * 24L * 60L * 60L * 1000L
        internal const val MAX_DEVICE_USES_HINT = 5

        const val FREE_MAX_BITRATE_MBPS = 35
        const val PRO_MAX_BITRATE_MBPS = 100

        @Volatile
        private var instance: ProLicenseManager? = null

        fun getInstance(context: Context): ProLicenseManager =
            instance ?: synchronized(this) {
                instance ?: ProLicenseManager(context.applicationContext).also { instance = it }
            }

        internal fun parseVerifyResponse(
            httpCode: Int,
            body: String,
            enforceMaxUsesBeforeIncrement: Boolean
        ): Result<VerifiedLicense> {
            val apiMessage = runCatching {
                JSONObject(body).optString("message", "").trim()
            }.getOrDefault("")

            if (httpCode == 404) {
                val friendly = if (apiMessage.contains("provided product", ignoreCase = true)) {
                    "Kode lisensi tidak cocok dengan produk ini. Pastikan kode berasal dari produk Gumroad yang sama & berstatus published."
                } else {
                    "Kode lisensi tidak ditemukan untuk produk ini."
                }
                return Result.failure(LicenseRevokedException(friendly))
            }
            if (httpCode !in 200..299) {
                return Result.failure(Exception("Server lisensi mengembalikan HTTP $httpCode. Coba lagi nanti."))
            }

            val json = JSONObject(body)
            if (!json.optBoolean("success", false)) {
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
            val subEnded = purchase.optString("subscription_ended_at", "").trim()
            val subFailed = purchase.optString("subscription_failed_at", "").trim()
            if ((subEnded.isNotEmpty() && !subEnded.equals("null", ignoreCase = true)) ||
                (subFailed.isNotEmpty() && !subFailed.equals("null", ignoreCase = true))
            ) {
                return Result.failure(LicenseRevokedException("Langganan lisensi Pro ini sudah berakhir atau gagal diperpanjang."))
            }

            val uses = json.optInt("uses", 0)
            if (enforceMaxUsesBeforeIncrement && uses >= MAX_DEVICE_USES_HINT) {
                return Result.failure(
                    LicenseRevokedException("Batas aktivasi perangkat ($MAX_DEVICE_USES_HINT) untuk lisensi ini telah tercapai.")
                )
            }

            val email = purchase.optString("email", "").trim()
            return Result.success(VerifiedLicense(email = email, uses = uses))
        }

        internal fun maskKey(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.length <= 8) return "••••"
            return "${trimmed.take(4)}••••${trimmed.takeLast(4)}"
        }

        internal fun detectPcFreeEdition(
            hasPcFeature: Boolean,
            hasArcFeature: Boolean,
            hardware: String,
            board: String,
            product: String
        ): Boolean {
            if (hasPcFeature || hasArcFeature) return true
            val fp = "$hardware $board $product".lowercase()
            return fp.contains("waydroid") || fp.contains("bliss")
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

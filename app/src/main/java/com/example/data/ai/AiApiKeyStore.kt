package com.example.data.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class AiProvider(
    val id: String,
    val label: String,
    val shortLabel: String,
    val badgeLabel: String,
    val keyHint: String,
    val supportsKeyInput: Boolean
) {
    FIREBASE_GEMINI(
        id = "firebase_gemini",
        label = "Firebase AI",
        shortLabel = "Firebase AI",
        badgeLabel = "FIREBASE AI",
        keyHint = "",
        supportsKeyInput = false
    ),
    GEMINI_API(
        id = "gemini_api",
        label = "Gemini API",
        shortLabel = "Gemini Key",
        badgeLabel = "GEMINI KEY",
        keyHint = "AIza...",
        supportsKeyInput = true
    ),
    OPENAI_CHATGPT(
        id = "openai_chatgpt",
        label = "ChatGPT (OpenAI)",
        shortLabel = "ChatGPT",
        badgeLabel = "OPENAI KEY",
        keyHint = "sk-...",
        supportsKeyInput = true
    );

    companion object {
        fun fromId(id: String?): AiProvider =
            entries.firstOrNull { it.id == id } ?: FIREBASE_GEMINI
    }
}

/**
 * Stores user-provided AI API keys encrypted locally with Android Keystore (AES-256-GCM).
 * Keys are never logged or backed up off-device.
 */
class AiApiKeyStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getSelectedProvider(): AiProvider =
        AiProvider.fromId(prefs.getString(KEY_SELECTED_PROVIDER, AiProvider.FIREBASE_GEMINI.id))

    fun setSelectedProvider(provider: AiProvider) {
        prefs.edit().putString(KEY_SELECTED_PROVIDER, provider.id).apply()
    }

    fun hasApiKey(provider: AiProvider): Boolean {
        if (!provider.supportsKeyInput) return false
        return !prefs.getString(encryptedPrefKey(provider), null).isNullOrBlank()
    }

    fun saveApiKey(provider: AiProvider, rawKey: String): Result<Unit> {
        if (!provider.supportsKeyInput) {
            return Result.failure(IllegalArgumentException("Provider ini tidak memerlukan API key."))
        }
        val cleaned = rawKey.trim()
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("API key tidak boleh kosong."))
        }
        if (cleaned.length < 16 || cleaned.length > 512) {
            return Result.failure(IllegalArgumentException("Panjang API key tidak valid."))
        }
        if (cleaned.any { it.isISOControl() || it.isWhitespace() }) {
            return Result.failure(IllegalArgumentException("API key tidak boleh mengandung spasi atau baris baru."))
        }
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(cleaned.toByteArray(Charsets.UTF_8))
            val payload = ByteArray(1 + iv.size + ciphertext.size)
            payload[0] = iv.size.toByte()
            System.arraycopy(iv, 0, payload, 1, iv.size)
            System.arraycopy(ciphertext, 0, payload, 1 + iv.size, ciphertext.size)
            val encoded = Base64.encodeToString(payload, Base64.NO_WRAP)
            prefs.edit().putString(encryptedPrefKey(provider), encoded).apply()
        }.recoverCatching {
            throw IllegalStateException("Gagal mengenkripsi API key di perangkat ini.")
        }
    }

    fun getApiKey(provider: AiProvider): String? {
        if (!provider.supportsKeyInput) return null
        val encoded = prefs.getString(encryptedPrefKey(provider), null) ?: return null
        return runCatching {
            val payload = Base64.decode(encoded, Base64.NO_WRAP)
            if (payload.size < 2) return null
            val ivLength = payload[0].toInt() and 0xFF
            if (ivLength !in 12..16 || payload.size <= 1 + ivLength) return null
            val iv = payload.copyOfRange(1, 1 + ivLength)
            val ciphertext = payload.copyOfRange(1 + ivLength, payload.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(GCM_TAG_BITS, iv)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), spec)
            val decrypted = cipher.doFinal(ciphertext)
            String(decrypted, Charsets.UTF_8)
        }.getOrNull()
    }

    fun clearApiKey(provider: AiProvider) {
        if (!provider.supportsKeyInput) return
        prefs.edit().remove(encryptedPrefKey(provider)).apply()
    }

    private fun encryptedPrefKey(provider: AiProvider): String =
        "enc_key_${provider.id}"

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        const val PREFS_NAME = "stockrender_ai_keys"
        private const val KEY_SELECTED_PROVIDER = "selected_ai_provider"
        private const val KEY_ALIAS = "stockrender_ai_api_key_master_v1"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }
}

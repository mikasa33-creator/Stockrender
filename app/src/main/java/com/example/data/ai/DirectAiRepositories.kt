package com.example.data.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.HttpsURLConnection

private const val GEMINI_API_ENDPOINT =
    "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"
private const val OPENAI_API_ENDPOINT =
    "https://api.openai.com/v1/chat/completions"
private const val OPENAI_MODEL = "gpt-4o-mini"
private const val CONNECT_TIMEOUT_MS = 20_000
private const val READ_TIMEOUT_MS = 50_000
private const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024

/**
 * Calls Gemini or OpenAI REST APIs directly over HTTPS using the user's own
 * locally encrypted API key. Never logs credentials or follows redirects.
 */
class DirectApiAiAnimationRepository(
    private val keyStore: AiApiKeyStore
) : AiAnimationRepository {

    override val requiresFirebaseSetup: Boolean = false

    override suspend fun generatePreset(request: AiPresetRequest): Result<AiGeneratedPreset> {
        val cleanedPrompt = request.prompt.trim()
        if (cleanedPrompt.isEmpty()) {
            return Result.failure(IllegalArgumentException("Masukkan deskripsi animasi terlebih dahulu."))
        }

        val provider = keyStore.getSelectedProvider()
        if (!provider.supportsKeyInput) {
            return Result.failure(IllegalStateException("Pilih provider Gemini API atau ChatGPT terlebih dahulu."))
        }

        val apiKey = keyStore.getApiKey(provider)
        if (apiKey.isNullOrBlank()) {
            return Result.failure(
                IllegalStateException("API key ${provider.label} belum diatur. Masukkan dan simpan API key terlebih dahulu.")
            )
        }

        return withContext(Dispatchers.IO) {
            when (provider) {
                AiProvider.GEMINI_API -> callGeminiRest(apiKey, request)
                AiProvider.OPENAI_CHATGPT -> callOpenAiRest(apiKey, request)
                AiProvider.FIREBASE_GEMINI -> Result.failure(IllegalStateException("Provider tidak sesuai."))
            }
        }
    }

    private fun callGeminiRest(apiKey: String, request: AiPresetRequest): Result<AiGeneratedPreset> {
        val body = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", SHARED_AI_SYSTEM_PROMPT))
                )
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", buildAiUserPrompt(request))))
                )
            )
            put(
                "generationConfig",
                JSONObject()
                    .put("responseMimeType", "application/json")
                    .put("temperature", 0.7)
                    .put("maxOutputTokens", 8192)
            )
        }

        val rawResponse = postJson(
            endpoint = GEMINI_API_ENDPOINT,
            headers = mapOf("x-goog-api-key" to apiKey),
            payload = body.toString(),
            providerLabel = AiProvider.GEMINI_API.label
        ).getOrElse { return Result.failure(it) }

        return runCatching {
            val root = JSONObject(rawResponse)
            val candidates = root.optJSONArray("candidates")
            val firstCandidate = candidates?.optJSONObject(0)
            val parts = firstCandidate?.optJSONObject("content")?.optJSONArray("parts")
            val text = buildString {
                if (parts != null) {
                    for (i in 0 until parts.length()) {
                        val partText = parts.optJSONObject(i)?.optString("text", "").orEmpty()
                        if (partText.isNotEmpty()) append(partText)
                    }
                }
            }
            parseAiPresetJson(text, AiProvider.GEMINI_API.label).getOrThrow()
        }.recoverCatching { err ->
            if (err is IllegalStateException) throw err
            throw IllegalStateException("Gagal membaca respons dari Gemini API.")
        }
    }

    private fun callOpenAiRest(apiKey: String, request: AiPresetRequest): Result<AiGeneratedPreset> {
        val body = JSONObject().apply {
            put("model", OPENAI_MODEL)
            put("temperature", 0.7)
            put("max_tokens", 4096)
            put("response_format", JSONObject().put("type", "json_object"))
            put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", SHARED_AI_SYSTEM_PROMPT))
                    .put(JSONObject().put("role", "user").put("content", buildAiUserPrompt(request)))
            )
        }

        val rawResponse = postJson(
            endpoint = OPENAI_API_ENDPOINT,
            headers = mapOf("Authorization" to "Bearer $apiKey"),
            payload = body.toString(),
            providerLabel = AiProvider.OPENAI_CHATGPT.label
        ).getOrElse { return Result.failure(it) }

        return runCatching {
            val root = JSONObject(rawResponse)
            val content = root.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content", "")
                .orEmpty()
            parseAiPresetJson(content, AiProvider.OPENAI_CHATGPT.label).getOrThrow()
        }.recoverCatching { err ->
            if (err is IllegalStateException) throw err
            throw IllegalStateException("Gagal membaca respons dari ChatGPT (OpenAI).")
        }
    }

    private fun postJson(
        endpoint: String,
        headers: Map<String, String>,
        payload: String,
        providerLabel: String
    ): Result<String> {
        var connection: HttpsURLConnection? = null
        return try {
            val url = URL(endpoint)
            if (!url.protocol.equals("https", ignoreCase = true)) {
                return Result.failure(SecurityException("Koneksi harus menggunakan HTTPS."))
            }
            connection = (url.openConnection() as HttpsURLConnection).apply {
                requestMethod = "POST"
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                useCaches = false
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }

            val bytes = payload.toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { out ->
                out.write(bytes)
                out.flush()
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.buffered()?.use { input ->
                val out = ByteArray(4096)
                val acc = StringBuilder()
                var total = 0
                while (true) {
                    val read = input.read(out)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_RESPONSE_BYTES) {
                        throw IOException("Respons terlalu besar.")
                    }
                    acc.append(String(out, 0, read, Charsets.UTF_8))
                }
                acc.toString()
            }.orEmpty()

            if (code in 200..299) {
                Result.success(body)
            } else {
                Result.failure(Exception(mapHttpError(code, providerLabel)))
            }
        } catch (_: SocketTimeoutException) {
            Result.failure(Exception("Waktu tunggu habis saat menghubungi $providerLabel. Coba lagi."))
        } catch (_: UnknownHostException) {
            Result.failure(Exception("Tidak ada koneksi internet untuk menghubungi $providerLabel."))
        } catch (e: IOException) {
            Result.failure(Exception("Gagal terhubung ke $providerLabel. Periksa koneksi internet Anda."))
        } catch (_: Exception) {
            Result.failure(Exception("Terjadi kesalahan saat memanggil $providerLabel."))
        } finally {
            connection?.disconnect()
        }
    }

    private fun mapHttpError(statusCode: Int, providerLabel: String): String = when (statusCode) {
        400 -> "Permintaan ditolak oleh $providerLabel (HTTP 400). Periksa format API key atau prompt."
        401, 403 -> "API key $providerLabel tidak valid atau tidak memiliki izin (HTTP $statusCode)."
        404 -> "Model $providerLabel tidak ditemukan (HTTP 404). Coba perbarui aplikasi."
        429 -> "Kuota atau batas permintaan $providerLabel sedang penuh (HTTP 429). Coba beberapa saat lagi."
        in 500..599 -> "Server $providerLabel sedang bermasalah (HTTP $statusCode). Silakan coba lagi."
        else -> "Permintaan ke $providerLabel gagal (HTTP $statusCode)."
    }
}

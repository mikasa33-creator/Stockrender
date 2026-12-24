package com.example.data.ai

import android.util.Log
import com.example.data.model.AspectTarget
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiAnimationRepo"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

enum class AiAnimationStyle(val label: String, val instructionHint: String) {
    CANVAS_PARTICLES(
        "Partikel Canvas",
        "Use HTML5 <canvas> 2D with requestAnimationFrame(now), smooth layered gradients, and crisp particle/wave motion."
    ),
    CSS_MOTION(
        "CSS @keyframes",
        "Prefer pure CSS @keyframes transforms, glowing radial/conic gradients, and geometric layered elements (no heavy JS)."
    ),
    MINIMAL_LUXURY(
        "Minimal Elegan",
        "Use refined obsidian/charcoal backgrounds with warm gold, champagne, or soft ivory geometric accents and slow calm movement."
    ),
    FUTURISTIC(
        "Futuristik",
        "Use crisp neon cyan/violet/amber perspective geometry, plexus lines, glowing pulses, and sleek high-tech energy."
    )
}

data class AiPresetRequest(
    val prompt: String,
    val style: AiAnimationStyle,
    val aspectTarget: AspectTarget,
    val durationSeconds: Int
)

data class AiGeneratedPreset(
    val name: String,
    val description: String,
    val htmlCode: String,
    val suggestedCategoryId: Int,
    val suggestedKeywords: String,
    val isSamplePlaceholder: Boolean = false
)

interface AiAnimationRepository {
    val requiresFirebaseSetup: Boolean
    suspend fun generatePreset(request: AiPresetRequest): Result<AiGeneratedPreset>
}

internal val SHARED_AI_SYSTEM_PROMPT = """
    You are an expert motion graphics designer and creative coder specializing in commercial stock video footage for Adobe Stock Contributor.
    Generate a complete, visually stunning, self-contained HTML5 document that animates smoothly as a professional stock B-roll background loop.

    Strict technical rules for htmlCode:
    1. MUST be a full standalone HTML document starting with <!DOCTYPE html><html><head>...<body>...
    2. MUST be 100% offline-safe: ZERO external URLs, ZERO CDN links, ZERO Google Fonts, ZERO external images or scripts.
    3. MUST be fully responsive to any resolution (1080p, 4K, 16:9, 9:16, 1:1) using width: 100vw; height: 100vh; overflow: hidden; margin: 0; padding: 0;.
       If using <canvas>, resize canvas.width = window.innerWidth and canvas.height = window.innerHeight on load and resize, and scale all sizes/widths relative to canvas width/height.
    4. Animate using EITHER requestAnimationFrame(draw) where draw(now) derives state directly from `now` (milliseconds) OR pure CSS @keyframes.
       Do NOT rely on setInterval, setTimeout, Math.random() per frame (causes flicker!), or user mouse interaction.
       Pre-seed any particle positions deterministically once before the draw loop.
    5. Commercial stock compliance: NO logos, NO brand names, NO copyrighted characters, NO distracting text overlays unless explicitly requested.
    6. Aim for high aesthetic craft: rich atmospheric gradients, depth layers, smooth easing, balanced color palette, clean motion.
    7. Keep code clean, bug-free, and well under 220 lines so it renders reliably and fast on mobile WebView.
""".trimIndent()

internal fun buildAiUserPrompt(request: AiPresetRequest): String = """
    Create a creative, commercial-grade Adobe Stock motion background HTML/CSS animation preset.
    User concept: ${request.prompt.trim()}
    Animation technique preference: ${request.style.label} (${request.style.instructionHint})
    Target aspect ratio: ${request.aspectTarget.label}
    Target clip duration: ${request.durationSeconds} seconds (try to make the motion rhythm feel natural and seamless over ~${request.durationSeconds}s).
    Return a single JSON object with keys:
    - "name": short catchy preset name (3-6 words, title case)
    - "description": one-sentence description of the animation aesthetic and use case in Bahasa Indonesia
    - "htmlCode": complete self-contained HTML5 document (<!DOCTYPE html>...) with inline CSS/JS/Canvas animation ready to render offline
    - "suggestedCategoryId": official Adobe Stock category ID integer between 1 and 21 (e.g. 8 for Graphic Resources, 19 for Technology, 11 for Landscapes)
    - "suggestedKeywords": 15 to 25 relevant comma-separated English keywords for Adobe Stock contributor upload
""".trimIndent()

internal fun stripOptionalCodeFence(raw: String): String {
    val trimmed = raw.trim()
    if (!trimmed.startsWith("```")) return trimmed
    val firstNewline = trimmed.indexOf('\n')
    val withoutStart = if (firstNewline >= 0) trimmed.substring(firstNewline + 1) else trimmed.removePrefix("```")
    return withoutStart.trimEnd().removeSuffix("```").trim()
}

internal fun parseAiPresetJson(rawJson: String, providerLabel: String): Result<AiGeneratedPreset> {
    val cleaned = stripOptionalCodeFence(rawJson)
    if (cleaned.isBlank()) {
        return Result.failure(IllegalStateException("$providerLabel mengembalikan respons kosong. Silakan coba lagi."))
    }
    return try {
        val json = JSONObject(cleaned)
        val name = json.optString("name", "AI Motion Footage").trim().ifBlank { "AI Motion Footage" }
        val description = json.optString("description", "").trim()
        val htmlCode = json.optString("htmlCode", "").trim()
        val categoryId = json.optInt("suggestedCategoryId", 8).coerceIn(1, 21)
        val keywords = json.optString("suggestedKeywords", "").trim()

        if (htmlCode.isBlank()) {
            return Result.failure(IllegalStateException("Kode HTML dari $providerLabel kosong. Coba jelaskan ide animasi lebih detail."))
        }

        Result.success(
            AiGeneratedPreset(
                name = name,
                description = description.ifBlank { "Animasi HTML/CSS kreatif hasil $providerLabel siap render." },
                htmlCode = htmlCode,
                suggestedCategoryId = categoryId,
                suggestedKeywords = keywords,
                isSamplePlaceholder = false
            )
        )
    } catch (_: Exception) {
        Result.failure(IllegalStateException("Format respons JSON dari $providerLabel tidak valid. Silakan coba lagi."))
    }
}

internal fun mapFirebaseAiError(error: Throwable): String {
    val raw = error.localizedMessage.orEmpty()
    val lower = raw.lowercase()
    return when {
        error is ResponseStoppedException ->
            "Output animasi terlalu panjang dan terpotong. Coba gunakan ide yang lebih singkat atau gaya CSS @keyframes."
        "firebaseapp" in lower || "initializeapp" in lower ->
            "Firebase AI belum terinisialisasi di APK ini. Pastikan app/google-services.json tersedia saat build."
        "app check" in lower || "attestation" in lower || Regex("\\b403\\b").containsMatchIn(lower) ->
            "Verifikasi Firebase App Check ditolak (HTTP 403). Pada APK debug di luar AI Studio, pakai tab Gemini API atau ChatGPT dengan API key sendiri agar langsung berjalan."
        error is QuotaExceededException || Regex("\\b429\\b").containsMatchIn(lower) || "quota" in lower ->
            "Kuota Firebase AI sedang penuh (HTTP 429). Tunggu sebentar atau pakai tab Gemini API / ChatGPT."
        Regex("\\b(?:503|504)\\b").containsMatchIn(lower) || "unavailable" in lower || "overloaded" in lower ->
            "Server Gemini AI sedang sibuk. Coba beberapa saat lagi."
        "unable to resolve host" in lower || "unknownhost" in lower ->
            "Tidak ada koneksi internet untuk menghubungi Gemini AI."
        raw.isNotBlank() -> raw
        else -> "Gagal terhubung ke Gemini AI."
    }
}

class FirebaseAiAnimationRepository : AiAnimationRepository {
    override val requiresFirebaseSetup: Boolean = false

    private val presetSchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string(description = "Short catchy preset name (3-6 words, title case)"),
            "description" to Schema.string(description = "One-sentence description of the animation aesthetic and use case in Bahasa Indonesia"),
            "htmlCode" to Schema.string(description = "Complete self-contained HTML5 document (<!DOCTYPE html>...) with inline CSS/JS/Canvas animation ready to render offline"),
            "suggestedCategoryId" to Schema.integer(description = "Official Adobe Stock category ID integer between 1 and 21 (e.g. 8 for Graphic Resources, 19 for Technology, 11 for Landscapes)"),
            "suggestedKeywords" to Schema.string(description = "15 to 25 relevant comma-separated English keywords for Adobe Stock contributor upload")
        )
    )

    private val sharedSystemInstruction = content {
        text(SHARED_AI_SYSTEM_PROMPT)
    }

    private fun buildModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = sharedSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = presetSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen rejects ThinkingLevel.MINIMAL with HTTP 400; use LOW.
        buildModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        buildModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    override suspend fun generatePreset(request: AiPresetRequest): Result<AiGeneratedPreset> {
        val cleanedPrompt = request.prompt.trim()
        if (cleanedPrompt.isEmpty()) {
            return Result.failure(IllegalArgumentException("Masukkan deskripsi animasi terlebih dahulu."))
        }

        val userPrompt = buildAiUserPrompt(request)

        return try {
            val jsonString = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(userPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString()
            }

            parseAiPresetJson(jsonString, "Gemini AI")
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI animation generation timed out after fallback attempt", e)
            Result.failure(Exception("Waktu tunggu habis saat membuat animasi. Silakan coba lagi."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI animation generation failed", e)
            Result.failure(Exception(mapFirebaseAiError(e)))
        }
    }
}

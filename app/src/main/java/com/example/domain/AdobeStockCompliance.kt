package com.example.domain

import com.example.data.local.RenderJobEntity
import com.example.data.model.AspectTarget
import com.example.data.model.ComplianceCheck
import com.example.data.model.ComplianceLevel
import com.example.data.model.ComplianceReport
import com.example.data.model.RenderConfig
import com.example.data.model.ResolutionTier
import com.example.video.HtmlSandbox
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

object AdobeStockCompliance {
    const val MIN_DURATION_SEC = 5
    const val MAX_DURATION_SEC = 60
    const val MAX_FILE_SIZE_BYTES = 3_900L * 1024L * 1024L // 3.9 GB
    const val MIN_SHORT_SIDE_PX = 1080

    fun resolveHtmlTargetDimensions(config: RenderConfig): Pair<Int, Int> {
        val shortSide = config.resolutionTier.shortSidePx
        val ratio = config.aspectTarget.ratio
        val (rawW, rawH) = when (config.aspectTarget) {
            AspectTarget.SQUARE_1_1 -> shortSide to shortSide
            AspectTarget.VERTICAL_9_16 -> shortSide to (shortSide / ratio).roundToInt()
            AspectTarget.LANDSCAPE_16_9 -> (shortSide * ratio).roundToInt() to shortSide
        }
        val evenW = (rawW + 1) and 1.inv()
        val evenH = (rawH + 1) and 1.inv()
        return evenW to evenH
    }

    fun estimateOutputSizeBytes(config: RenderConfig): Long {
        val durationSec = config.durationSeconds.coerceAtLeast(1).toDouble()
        val totalBits = (config.bitrateMbps * 1_000_000.0) * durationSec
        return (totalBits / 8.0 * 1.03).roundToLong()
    }

    fun evaluateHtml(html: String, config: RenderConfig): ComplianceReport {
        val (targetW, targetH) = resolveHtmlTargetDimensions(config)
        val shortSide = minOf(targetW, targetH)
        val longSide = maxOf(targetW, targetH)
        val estimatedBytes = estimateOutputSizeBytes(config)
        val externalUrls = HtmlSandbox.detectExternalUrls(html)
        val hasAnimation = HtmlSandbox.detectAnimationHint(html)
        val checks = mutableListOf<ComplianceCheck>()

        // 1. HTML Content check
        checks += when {
            html.isBlank() -> ComplianceCheck(
                id = "html_empty",
                label = "Kode HTML",
                detail = "Editor kosong. Tempel kode HTML atau pilih template siap pakai.",
                level = ComplianceLevel.FAIL
            )
            !hasAnimation -> ComplianceCheck(
                id = "html_static",
                label = "Animasi Kode",
                detail = "Belum terdeteksi Canvas, SVG, @keyframes, atau requestAnimationFrame.",
                level = ComplianceLevel.WARNING
            )
            else -> ComplianceCheck(
                id = "html_ok",
                label = "Kode HTML",
                detail = "Animasi terdeteksi & siap dirender per-frame secara presisi.",
                level = ComplianceLevel.PASS
            )
        }

        // 2. External asset warning (offline sandbox blocks http/https)
        if (externalUrls.isNotEmpty()) {
            checks += ComplianceCheck(
                id = "external_urls",
                label = "Aset Eksternal",
                detail = "${externalUrls.size} URL eksternal terdeteksi (diblokir sandbox offline). Gunakan CSS/Canvas/JS inline.",
                level = ComplianceLevel.WARNING
            )
        }

        // 3. Duration (5 - 60 sec)
        checks += when {
            config.durationSeconds < MIN_DURATION_SEC -> ComplianceCheck(
                id = "duration",
                label = "Durasi Output",
                detail = "${config.durationSeconds} dtk — di bawah batas minimum 5 dtk Adobe Stock.",
                level = ComplianceLevel.FAIL
            )
            config.durationSeconds > MAX_DURATION_SEC -> ComplianceCheck(
                id = "duration",
                label = "Durasi Output",
                detail = "${config.durationSeconds} dtk — melebihi batas maksimum 60 dtk.",
                level = ComplianceLevel.FAIL
            )
            else -> ComplianceCheck(
                id = "duration",
                label = "Durasi Output",
                detail = "${config.durationSeconds} dtk (${config.durationSeconds * config.frameRate.fps.roundToInt()} frame) sesuai batas 5–60 dtk.",
                level = ComplianceLevel.PASS
            )
        }

        // 4. Resolution (>= 1080p)
        checks += if (shortSide < MIN_SHORT_SIDE_PX) {
            ComplianceCheck(
                id = "resolution",
                label = "Resolusi Output",
                detail = "${targetW}×${targetH} di bawah standar 1080p (mode draf, akan ditolak Adobe Stock).",
                level = ComplianceLevel.WARNING
            )
        } else {
            ComplianceCheck(
                id = "resolution",
                label = "Resolusi Output",
                detail = "${targetW}×${targetH} (${if (shortSide >= 2160) "4K UHD" else "Full HD"}) Rec.709 SDR siap unggah.",
                level = ComplianceLevel.PASS
            )
        }

        // 5. Bitrate
        val recommendedMinMbps = if (longSide >= 3000) 40 else 18
        checks += if (config.bitrateMbps < recommendedMinMbps) {
            ComplianceCheck(
                id = "bitrate",
                label = "Bitrate Video",
                detail = "${config.bitrateMbps} Mbps cukup rendah untuk ${config.resolutionTier.shortLabel} (saran ≥ $recommendedMinMbps Mbps).",
                level = ComplianceLevel.WARNING
            )
        } else {
            ComplianceCheck(
                id = "bitrate",
                label = "Bitrate Video",
                detail = "${config.bitrateMbps} Mbps (${config.codec.shortLabel}) menjaga ketajaman gradien & garis.",
                level = ComplianceLevel.PASS
            )
        }

        // 6. Audio (Always muted from HTML canvas)
        checks += ComplianceCheck(
            id = "audio",
            label = "Trek Audio",
            detail = "Otomatis bisu — bebas risiko penolakan hak cipta musik.",
            level = ComplianceLevel.PASS
        )

        // 7. File Size
        checks += if (estimatedBytes > MAX_FILE_SIZE_BYTES) {
            ComplianceCheck(
                id = "size",
                label = "Estimasi Ukuran",
                detail = "${formatFileSize(estimatedBytes)} melebihi batas maksimum 3.9 GB.",
                level = ComplianceLevel.FAIL
            )
        } else {
            ComplianceCheck(
                id = "size",
                label = "Estimasi Ukuran",
                detail = "${formatFileSize(estimatedBytes)} (maks 3.9 GB).",
                level = ComplianceLevel.PASS
            )
        }

        val overall = when {
            checks.any { it.level == ComplianceLevel.FAIL } -> ComplianceLevel.FAIL
            checks.any { it.level == ComplianceLevel.WARNING } -> ComplianceLevel.WARNING
            else -> ComplianceLevel.PASS
        }
        return ComplianceReport(checks, overall)
    }

    fun sanitizeOutputFilename(raw: String, fallbackSuffix: String = "html"): String {
        val withoutExt = raw.trim().removeSuffix(".mp4").removeSuffix(".MP4")
        val cleaned = withoutExt
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_\\-\\s]"), "")
            .replace(Regex("[\\s\\-]+"), "_")
            .trim('_')
            .take(64)
        val base = cleaned.ifBlank { "motion_$fallbackSuffix" }
        return "$base.mp4"
    }

    fun suggestHtmlFilename(config: RenderConfig, baseName: String = "html_footage"): String {
        val resTag = when (config.resolutionTier) {
            ResolutionTier.UHD_4K -> "4k"
            ResolutionTier.FHD_1080 -> "1080p"
            ResolutionTier.HD_720 -> "720p"
        }
        val fpsTag = "${config.frameRate.fps.roundToInt()}fps"
        return sanitizeOutputFilename("${baseName}_${resTag}_$fpsTag")
    }

    fun formatDurationTimecode(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val totalSeconds = clamped / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }

    fun formatSeconds(ms: Long): String {
        val sec = ms / 1000.0
        return String.format(Locale.US, "%.1f dtk", sec)
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            else -> String.format(Locale.US, "%.0f KB", kb)
        }
    }

    fun buildAdobeStockCsv(jobs: List<RenderJobEntity>): String {
        val sb = StringBuilder()
        sb.appendLine("Filename,Title,Keywords,Category,Releases")
        for (job in jobs) {
            val filename = csvEscape(job.outputFileName)
            val title = csvEscape(
                job.title.ifBlank { job.outputFileName.substringBeforeLast('.').replace('_', ' ') }
            )
            val keywords = csvEscape(job.keywords)
            val category = job.categoryId.coerceIn(1, 21).toString()
            val releases = csvEscape(job.releases)
            sb.appendLine("$filename,$title,$keywords,$category,$releases")
        }
        return sb.toString()
    }

    private fun csvEscape(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        val escaped = value.replace("\"", "\"\"")
        return if (needsQuotes) "\"$escaped\"" else escaped
    }
}

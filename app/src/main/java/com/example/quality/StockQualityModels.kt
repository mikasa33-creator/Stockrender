package com.example.quality

import android.graphics.Bitmap
import android.net.Uri

enum class QcIssueSeverity {
    PASS,
    WARN,
    FAIL
}

enum class QcVerdict(val label: String) {
    READY("Siap Upload"),
    CHECK("Perlu Cek"),
    DUPLICATE("Mirip / Skip"),
    REJECT_RISK("Risiko Ditolak")
}

enum class QcFilter {
    ALL,
    READY,
    SIMILAR,
    ISSUES
}

enum class SimilaritySensitivity(
    val label: String,
    val thresholdPercent: Int
) {
    STRICT("Ketat", 70),
    NORMAL("Normal", 78),
    LOOSE("Longgar", 86)
}

data class QcMetricIssue(
    val label: String,
    val detail: String,
    val severity: QcIssueSeverity
)

data class QcRawMetrics(
    val width: Int,
    val height: Int,
    val megapixels: Double,
    val sharpnessScore: Int,
    val noiseCleanScore: Int,
    val meanLuma: Int,
    val shadowClipPercent: Double,
    val highlightClipPercent: Double,
    val bandingRiskScore: Int,
    val dHash: Long,
    val colorHistogram: FloatArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is QcRawMetrics) return false
        return width == other.width &&
            height == other.height &&
            megapixels == other.megapixels &&
            sharpnessScore == other.sharpnessScore &&
            noiseCleanScore == other.noiseCleanScore &&
            meanLuma == other.meanLuma &&
            shadowClipPercent == other.shadowClipPercent &&
            highlightClipPercent == other.highlightClipPercent &&
            bandingRiskScore == other.bandingRiskScore &&
            dHash == other.dHash &&
            colorHistogram.contentEquals(other.colorHistogram)
    }

    override fun hashCode(): Int {
        var result = width
        result = 31 * result + height
        result = 31 * result + dHash.hashCode()
        result = 31 * result + colorHistogram.contentHashCode()
        return result
    }
}

data class QcAssetReport(
    val id: String,
    val uri: Uri,
    val displayName: String,
    val thumbnail: Bitmap?,
    val metrics: QcRawMetrics,
    val qualityScore: Int,
    val issues: List<QcMetricIssue>,
    val verdict: QcVerdict,
    val clusterId: Int? = null,
    val isClusterWinner: Boolean = false,
    val highestSimilarityPercent: Int = 0,
    val mostSimilarName: String? = null
)

data class QcCluster(
    val clusterId: Int,
    val winnerId: String,
    val memberIds: List<String>,
    val maxSimilarityPercent: Int
)

data class QcBatchSummary(
    val totalCount: Int = 0,
    val readyCount: Int = 0,
    val checkCount: Int = 0,
    val duplicateCount: Int = 0,
    val rejectRiskCount: Int = 0,
    val clusterCount: Int = 0
)

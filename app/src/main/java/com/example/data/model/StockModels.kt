package com.example.data.model

enum class VideoCodec(val label: String, val shortLabel: String) {
    H264("H.264 / AVC (Kompatibel Penuh)", "H.264"),
    H265("H.265 / HEVC (Efisien)", "HEVC")
}

enum class ResolutionTier(val label: String, val shortLabel: String, val shortSidePx: Int) {
    HD_720("720p (Draf Cepat)", "720p", 720),
    FHD_1080("Full HD (1080p)", "1080p", 1080),
    UHD_4K("4K UHD (2160p)", "4K UHD", 2160)
}

enum class AspectTarget(val label: String, val shortLabel: String, val ratio: Float) {
    LANDSCAPE_16_9("16:9 Lanskap", "16:9", 16f / 9f),
    VERTICAL_9_16("9:16 Vertikal", "9:16", 9f / 16f),
    SQUARE_1_1("1:1 Persegi", "1:1", 1f)
}

enum class FrameRateOption(val label: String, val fps: Float) {
    FPS_24("24 fps", 24f),
    FPS_25("25 fps", 25f),
    FPS_30("30 fps", 30f),
    FPS_60("60 fps", 60f)
}

enum class ComplianceLevel {
    PASS,
    WARNING,
    FAIL
}

data class ComplianceCheck(
    val id: String,
    val label: String,
    val detail: String,
    val level: ComplianceLevel
)

data class ComplianceReport(
    val checks: List<ComplianceCheck>,
    val overallLevel: ComplianceLevel
) {
    val passCount: Int get() = checks.count { it.level == ComplianceLevel.PASS }
    val failCount: Int get() = checks.count { it.level == ComplianceLevel.FAIL }
    val warningCount: Int get() = checks.count { it.level == ComplianceLevel.WARNING }
}

enum class CinemaColorGrade(
    val id: String,
    val label: String,
    val subtitle: String,
    val cssFilter: String,
    val tintRgba: String,
    val isPro: Boolean
) {
    NONE(
        id = "none",
        label = "Natural",
        subtitle = "Warna asli tanpa filter",
        cssFilter = "",
        tintRgba = "",
        isPro = false
    ),
    CINEMA_WARM(
        id = "cinema_warm",
        label = "Cinema Warm",
        subtitle = "Tone amber hangat & kontras halus",
        cssFilter = "contrast(1.06) saturate(1.14) sepia(0.14)",
        tintRgba = "rgba(255,168,58,0.08)",
        isPro = true
    ),
    CYBER_COOL(
        id = "cyber_cool",
        label = "Cyber Cool",
        subtitle = "Nuansa teal/biru futuristik tajam",
        cssFilter = "contrast(1.1) saturate(1.2) hue-rotate(-8deg)",
        tintRgba = "rgba(42,175,255,0.09)",
        isPro = true
    ),
    LUXURY_GOLD(
        id = "luxury_gold",
        label = "Luxury Gold",
        subtitle = "Highlight emas elegan & dalam",
        cssFilter = "contrast(1.09) brightness(1.02) saturate(1.18) sepia(0.22)",
        tintRgba = "rgba(245,190,65,0.10)",
        isPro = true
    ),
    NOIR_MATTE(
        id = "noir_matte",
        label = "Noir Matte",
        subtitle = "Monokrom kontras sinematik",
        cssFilter = "grayscale(1) contrast(1.22) brightness(0.96)",
        tintRgba = "rgba(18,20,26,0.12)",
        isPro = true
    )
}

data class RenderConfig(
    val presetId: String? = "preset_fhd_30",
    val presetName: String = "FHD 1080p 30fps",
    val resolutionTier: ResolutionTier = ResolutionTier.FHD_1080,
    val aspectTarget: AspectTarget = AspectTarget.LANDSCAPE_16_9,
    val codec: VideoCodec = VideoCodec.H264,
    val frameRate: FrameRateOption = FrameRateOption.FPS_30,
    val bitrateMbps: Int = 25,
    val durationSeconds: Int = 10,
    val removeAudio: Boolean = true,
    val toneMapHdrToSdr: Boolean = true,
    val lowCpuMode: Boolean = true,
    val colorGrade: CinemaColorGrade = CinemaColorGrade.NONE,
    val vignetteEnabled: Boolean = false,
    val outputFileName: String = "gelombang_emas_1080p_30fps.mp4"
) {
    val clipDurationMs: Long
        get() = durationSeconds.coerceIn(1, 300) * 1000L
}

data class StockCategory(
    val id: Int,
    val nameId: String,
    val nameEn: String
)

object AdobeStockCategories {
    val ALL: List<StockCategory> = listOf(
        StockCategory(1, "Hewan", "Animals"),
        StockCategory(2, "Bangunan & Arsitektur", "Buildings and Architecture"),
        StockCategory(3, "Bisnis", "Business"),
        StockCategory(4, "Minuman", "Drinks"),
        StockCategory(5, "Lingkungan", "The Environment"),
        StockCategory(6, "Perasaan & Emosi", "States of Mind"),
        StockCategory(7, "Makanan", "Food"),
        StockCategory(8, "Sumber Grafis", "Graphic Resources"),
        StockCategory(9, "Hobi & Rekreasi", "Hobbies and Leisure"),
        StockCategory(10, "Industri", "Industry"),
        StockCategory(11, "Lanskap", "Landscapes"),
        StockCategory(12, "Gaya Hidup", "Lifestyle"),
        StockCategory(13, "Orang", "People"),
        StockCategory(14, "Tumbuhan & Bunga", "Plants and Flowers"),
        StockCategory(15, "Budaya & Agama", "Culture and Religion"),
        StockCategory(16, "Sains", "Science"),
        StockCategory(17, "Isu Sosial", "Social Issues"),
        StockCategory(18, "Olahraga", "Sports"),
        StockCategory(19, "Teknologi", "Technology"),
        StockCategory(20, "Transportasi", "Transport"),
        StockCategory(21, "Perjalanan", "Travel")
    )

    fun byId(id: Int): StockCategory = ALL.firstOrNull { it.id == id } ?: ALL[7]
}

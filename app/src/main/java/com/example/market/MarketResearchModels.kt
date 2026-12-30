package com.example.market

enum class MarketCompetitionLevel(val label: String) {
    LOW("Rendah"),
    MEDIUM("Sedang"),
    HIGH("Tinggi")
}

enum class MarketFormat(val label: String, val promptTag: String) {
    PHOTO("Foto 4K", "editorial commercial stock photography, natural optical depth"),
    ILLUSTRATION("Ilustrasi", "clean modern commercial illustration, cohesive palette, crisp vector-like edges"),
    VIDEO_LOOP("Video Loop", "seamless looping abstract motion background, smooth cinematic movement, Rec.709 color")
}

enum class MarketWindowStatus(val label: String) {
    UPLOAD_NOW("UPLOAD SEKARANG"),
    NEXT_MONTH("SIAPKAN BULAN DEPAN"),
    EVERGREEN("EVERGREEN"),
    UPCOMING("MUSIM MENDATANG")
}

enum class MarketBuyerPersona(val label: String, val keywordPack: List<String>) {
    DESIGNER(
        label = "Desainer",
        keywordPack = listOf("copy space", "mockup", "banner", "background", "layout", "branding", "template")
    ),
    SME_SOCIAL(
        label = "UMKM & Sosmed",
        keywordPack = listOf("social media", "promotion", "marketing", "small business", "story", "modern", "clean")
    ),
    CORPORATE(
        label = "Korporat",
        keywordPack = listOf("corporate", "business", "presentation", "professional", "finance", "strategy", "trust")
    ),
    WEB_UI(
        label = "Web & UI",
        keywordPack = listOf("website", "hero background", "digital", "interface", "technology", "abstract", "minimal")
    )
}

enum class MarketMoodStyle(
    val label: String,
    val promptLighting: String,
    val keywordPack: List<String>
) {
    MINIMAL_CLEAN(
        label = "Minimalis Cerah",
        promptLighting = "soft diffused daylight, airy negative space, clean neutral surfaces",
        keywordPack = listOf("minimal", "minimalist", "bright", "clean", "white", "airy", "negative space")
    ),
    LUXURY_DARK(
        label = "Mewah Gelap",
        promptLighting = "dramatic rim lighting, deep matte shadows, subtle warm gold specular highlights",
        keywordPack = listOf("luxury", "dark", "elegant", "premium", "gold", "dramatic", "moody")
    ),
    PASTEL_SOFT(
        label = "Pastel Lembut",
        promptLighting = "gentle studio softbox lighting, soft pastel color harmony, smooth gradients",
        keywordPack = listOf("pastel", "soft", "gentle", "calm", "aesthetic", "dreamy", "gradient")
    ),
    NEON_TECH(
        label = "Neon Tech",
        promptLighting = "volumetric cyan and amber rim glow, futuristic dark studio depth, crisp reflections",
        keywordPack = listOf("futuristic", "neon", "tech", "glow", "cyber", "modern", "digital")
    ),
    NATURAL_WARM(
        label = "Natural Hangat",
        promptLighting = "golden hour warm sunlight, organic shadows, authentic tactile materials",
        keywordPack = listOf("warm", "organic", "natural", "sunlight", "authentic", "earth tone", "cozy")
    )
}

enum class MarketFilter(val label: String) {
    ALL("Semua"),
    UPLOAD_NOW("Upload Sekarang"),
    LOW_COMP("Saingan Rendah"),
    EVERGREEN("Evergreen"),
    VIDEO_LOOP("Video Loop")
}

enum class MarketTab(val label: String) {
    RADAR("Radar Pasar H-60"),
    BRIEF_BUILDER("Generator Brief & SEO")
}

data class MarketNiche(
    val id: String,
    val title: String,
    val subtitle: String,
    val categoryId: Int,
    val demandScore: Int,
    val competition: MarketCompetitionLevel,
    val format: MarketFormat,
    val targetMonths: List<Int>,
    val isPro: Boolean,
    val peakEventLabel: String,
    val buyerUseCase: String,
    val antiSimilarAngles: List<String>,
    val rejectRisks: List<String>,
    val keywords: List<String>,
    val basePromptSubject: String
)

data class MarketNicheCardState(
    val niche: MarketNiche,
    val windowStatus: MarketWindowStatus,
    val monthsUntilPeak: Int,
    val windowLabel: String
)

data class BriefPromptVariant(
    val label: String,
    val angleSummary: String,
    val promptText: String
)

data class GeneratedStockBrief(
    val topic: String,
    val format: MarketFormat,
    val buyer: MarketBuyerPersona,
    val mood: MarketMoodStyle,
    val categoryId: Int,
    val titles: List<String>,
    val keywords: List<String>,
    val promptVariants: List<BriefPromptVariant>,
    val antiSimilarTips: List<String>,
    val bannedWordsRemoved: List<String>,
    val readinessScore: Int
)

data class AppliedMetadataPack(
    val label: String,
    val title: String,
    val keywords: String,
    val categoryId: Int
)

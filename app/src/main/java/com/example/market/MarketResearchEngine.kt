package com.example.market

import com.example.quality.QcAssetReport
import com.example.quality.QcVerdict
import java.util.Locale

object MarketResearchEngine {
    const val FREE_MAX_CSV_ROWS = 1

    private val MONTH_NAMES_ID = listOf(
        "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
        "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
    )

    // Words Adobe Stock rejects or penalizes as spam, technical tags, or trademark triggers
    private val BANNED_WORDS = listOf(
        "ai generated", "midjourney", "chatgpt", "dall-e", "dalle", "stable diffusion",
        "adobe stock", "shutterstock", "getty", "istock", "unsplash",
        "copyright", "trademark", "watermark", "free", "best", "cheap", "viral",
        "4k", "8k", "hd", "uhd", "high quality", "ultra sharp", "trending",
        "iphone", "apple", "samsung", "nike", "adidas", "coca cola", "disney",
        "marvel", "lego", "tesla", "gucci", "rolex", "google", "instagram", "tiktok"
    )

    val CURATED_NICHES: List<MarketNiche> = listOf(
        MarketNiche(
            id = "ramadan_eid_luxury",
            title = "Ramadan & Eid Luxury Copy Space",
            subtitle = "Lentera minimalis, siluet lengkung, ruang teks kosong untuk promo brand.",
            categoryId = 8,
            demandScore = 95,
            competition = MarketCompetitionLevel.MEDIUM,
            format = MarketFormat.PHOTO,
            targetMonths = listOf(2, 3, 4),
            isPro = false,
            peakEventLabel = "Ramadan & Idul Fitri",
            buyerUseCase = "Banner diskon, kartu ucapan perusahaan, background feed brand Muslim & retail.",
            antiSimilarAngles = listOf(
                "Macro tekstur kuningan lentera dengan bokeh hangat di sisi kanan",
                "Flatlay kurma, teh mint, & pita linen cream dari sudut top-down 90°",
                "Arsitektur lengkung plaster putih dengan bayangan matahari sore (tanpa teks)"
            ),
            rejectRisks = listOf(
                "Hindari teks kaligrafi AI yang huruf Arabnya rusak/acak",
                "Jangan ulangi satu posisi lentera dengan 5 variasi warna saja"
            ),
            keywords = listOf(
                "ramadan", "eid", "eid mubarak", "islamic", "lantern", "crescent", "copy space",
                "background", "luxury", "gold", "arch", "shadow", "minimalist", "greeting",
                "banner", "elegant", "warm", "middle eastern", "holiday", "celebration",
                "spirituality", "festive", "cream", "podium", "decor", "flatlay"
            ),
            basePromptSubject = "minimalist sculptural brass lantern beside a matte cream plaster arch and soft palm leaf shadows"
        ),
        MarketNiche(
            id = "product_podium_empty",
            title = "Podium Produk & Mockup Bayangan",
            subtitle = "Panggung kosong batu travertine / kaca untuk kosmetik & UMKM.",
            categoryId = 8,
            demandScore = 92,
            competition = MarketCompetitionLevel.LOW,
            format = MarketFormat.PHOTO,
            targetMonths = emptyList(),
            isPro = false,
            peakEventLabel = "Evergreen",
            buyerUseCase = "Placeholder produk skincare, parfum, minuman botol, dan mockup landing page.",
            antiSimilarAngles = listOf(
                "Podium silinder batu travertine dengan sinar matahari diagonal pagi",
                "Panggung kaca akrilik buram di atas riak air jernih minimalis",
                "Sudut rendah dramatis podium beton gelap dengan cahaya rim hangat"
            ),
            rejectRisks = listOf(
                "Pastikan permukaan podium rata & bebas artefak tekstur aneh",
                "Jangan menaruh botol berlabel palsu atau teks gibberish"
            ),
            keywords = listOf(
                "podium", "stage", "pedestal", "product display", "mockup", "empty", "travertine",
                "stone", "minimalist", "shadow", "sunlight", "cosmetic", "skincare", "stand",
                "copy space", "background", "beige", "neutral", "clean", "studio", "platform",
                "branding", "showcase", "modern", "organic", "aesthetic"
            ),
            basePromptSubject = "empty matte travertine cylinder product display podium on textured limestone with diagonal window shadows"
        ),
        MarketNiche(
            id = "clean_ai_data_loop",
            title = "Loop Data AI & Jaringan Bersih",
            subtitle = "Motion background abstrak untuk intro presentasi teknologi & SaaS.",
            categoryId = 19,
            demandScore = 91,
            competition = MarketCompetitionLevel.LOW,
            format = MarketFormat.VIDEO_LOOP,
            targetMonths = emptyList(),
            isPro = false,
            peakEventLabel = "Evergreen",
            buyerUseCase = "Video background presentasi startup, YouTube tech explainer, & hero website.",
            antiSimilarAngles = listOf(
                "Garis gelombang optik biru-cyan tipis mengalir horizontal lembut",
                "Grid titik geometris monokrom gelap berdenyut sinkron 60fps",
                "Pita kaca transparan bergerak diagonal di atas gradasi navy dalam"
            ),
            rejectRisks = listOf(
                "Hindari banding gradasi kasar (pakai bitrate tinggi & grain halus)",
                "Jaga transisi loop tetap mulus tanpa lonjakan frame akhir ke awal"
            ),
            keywords = listOf(
                "technology", "abstract", "data", "network", "ai", "digital", "loop", "background",
                "motion", "futuristic", "science", "wave", "grid", "cyan", "dark", "modern",
                "cyber", "connection", "flow", "minimal", "corporate", "presentation", "clean",
                "energy", "circuit", "analytics"
            ),
            basePromptSubject = "minimal seamless looping abstract flowing data wave lines on deep midnight slate background"
        ),
        MarketNiche(
            id = "sea_sme_cafe",
            title = "UMKM & Kafe Asia Tenggara",
            subtitle = "Suasana kopi artisan, meja kasir modern, & kemasan ramah lingkungan lokal.",
            categoryId = 3,
            demandScore = 88,
            competition = MarketCompetitionLevel.LOW,
            format = MarketFormat.PHOTO,
            targetMonths = emptyList(),
            isPro = false,
            peakEventLabel = "Evergreen",
            buyerUseCase = "Artikel bisnis lokal, promo fintech, aplikasi kasir, dan brand F&B regional.",
            antiSimilarAngles = listOf(
                "Close-up tangan menuang es kopi gula aren di meja kayu kafe tropis",
                "Sudut lebar interior kedai kopi modern pagi hari dengan ruang kosong teks",
                "Kemasan paper bag cokelat polos tanpa merek di rak kayu artisan"
            ),
            rejectRisks = listOf(
                "Hindari jari/tangan cacat pada pose menuang kopi atau memegang HP",
                "Pastikan gelas & kemasan 100% tanpa logo merek asli"
            ),
            keywords = listOf(
                "cafe", "coffee shop", "small business", "southeast asia", "artisan", "iced coffee",
                "wooden table", "barista", "startup", "packaging", "kraft paper", "eco friendly",
                "local business", "minimal", "morning light", "tropical", "interior", "hospitality",
                "counter", "retail", "modern", "authentic", "beverage", "entrepreneur"
            ),
            basePromptSubject = "minimalist unbranded kraft coffee packaging and iced palm sugar latte on warm teak wood table in tropical morning light"
        ),
        MarketNiche(
            id = "lunar_new_year",
            title = "Lunar New Year Modern Merah-Emas",
            subtitle = "Siluet lampion kertas & kelopak plum modern tanpa teks karakter.",
            categoryId = 8,
            demandScore = 90,
            competition = MarketCompetitionLevel.MEDIUM,
            format = MarketFormat.ILLUSTRATION,
            targetMonths = listOf(1, 2),
            isPro = true,
            peakEventLabel = "Imlek / Spring Festival",
            buyerUseCase = "Banner promo e-commerce, amplop digital, undangan acara corporate Asia.",
            antiSimilarAngles = listOf(
                "Komposisi vertikal kertas potong berlapis (paper-cut) merah marun & emas",
                "Ranting bunga plum minimal di sudut kiri dengan area kosong luas di kanan",
                "Tekstur sutra merah gelap dengan garis gelombang tinta emas tipis"
            ),
            rejectRisks = listOf(
                "Jangan menghasilkan huruf Mandarin acak yang tidak bermakna",
                "Hindari ornamen naga yang terlalu mirip dalam satu batch upload"
            ),
            keywords = listOf(
                "lunar new year", "chinese new year", "spring festival", "red", "gold", "lantern",
                "paper cut", "oriental", "holiday", "celebration", "blossom", "silk", "luxury",
                "copy space", "banner", "minimal", "pattern", "tradition", "festive", "asian",
                "background", "decoration", "elegant", "wave", "greeting"
            ),
            basePromptSubject = "layered crimson and brushed gold paper-cut festive lantern silhouette with delicate plum blossom branch and generous copy space"
        ),
        MarketNiche(
            id = "valentine_minimal",
            title = "Valentine Minimalis Elegan",
            subtitle = "Palet blush, linen, & kaca tanpa ikon hati klise murahan.",
            categoryId = 12,
            demandScore = 82,
            competition = MarketCompetitionLevel.MEDIUM,
            format = MarketFormat.PHOTO,
            targetMonths = listOf(2),
            isPro = true,
            peakEventLabel = "Hari Valentine",
            buyerUseCase = "Promo parfum, cokelat artisan, restoran romantis, & kartu ucapan modern.",
            antiSimilarAngles = listOf(
                "Bunga mawar kering pastel di atas kain sutra dengan cahaya jendela lembut",
                "Pita satin burgundy melingkari amplop kertas tekstur polos tanpa tulisan",
                "Bayangan kaca berpola lembut pada permukaan marmer blush hangat"
            ),
            rejectRisks = listOf(
                "Hindari spam balon hati merah 3D yang sudah penuh di Adobe Stock"
            ),
            keywords = listOf(
                "valentine", "romance", "minimal", "blush", "pastel", "silk", "ribbon", "envelope",
                "gift", "rose", "shadow", "luxury", "copy space", "elegant", "invitation",
                "wedding", "anniversary", "love", "feminine", "aesthetic", "flatlay", "soft"
            ),
            basePromptSubject = "delicate dried blush rose beside an unbranded textured cotton envelope and satin ribbon on warm marble"
        ),
        MarketNiche(
            id = "womens_day_modern",
            title = "Hari Perempuan & Kepemimpinan",
            subtitle = "Ilustrasi flat editorial & simbol kolaborasi inklusif modern.",
            categoryId = 16,
            demandScore = 85,
            competition = MarketCompetitionLevel.MEDIUM,
            format = MarketFormat.ILLUSTRATION,
            targetMonths = listOf(3),
            isPro = true,
            peakEventLabel = "International Women's Day",
            buyerUseCase = "Kampanye HR perusahaan, konten NGO, blog karier, & poster acara Maret.",
            antiSimilarAngles = listOf(
                "Siluet botanical abstrak ungu-terakota dengan garis wajah monoline minimal",
                "Flatlay jurnal kerja, teh herbal, & bunga mimosa kuning di meja linen",
                "Palet pastel modern dengan simbol tangan saling menopang bergaya editorial"
            ),
            rejectRisks = listOf(
                "Periksa anatomi jari/wajah jika menampilkan karakter manusia"
            ),
            keywords = listOf(
                "womens day", "international", "empowerment", "equality", "leadership", "diversity",
                "botanical", "editorial", "pastel", "minimal", "purple", "terracotta", "community",
                "strength", "illustration", "poster", "banner", "copy space", "support", "growth"
            ),
            basePromptSubject = "editorial minimalist botanical illustration with warm terracotta, lilac, and cream organic shapes and generous text area"
        ),
        MarketNiche(
            id = "earth_day_eco",
            title = "Earth Day & Eco Packaging",
            subtitle = "Material daur ulang, daun tropis, & energi bersih untuk laporan ESG.",
            categoryId = 6,
            demandScore = 89,
            competition = MarketCompetitionLevel.LOW,
            format = MarketFormat.PHOTO,
            targetMonths = listOf(4),
            isPro = true,
            peakEventLabel = "Earth Day / ESG",
            buyerUseCase = "Laporan sustainability perusahaan, website energi hijau, & brand organik.",
            antiSimilarAngles = listOf(
                "Macro serat kertas daur ulang hijau sage dengan embun daun segar",
                "Panel surya bersih dilihat dari sudut arsitektural langit pagi",
                "Komposisi wadah bambu dan sabun batang organik di atas batu sungai"
            ),
            rejectRisks = listOf(
                "Jangan menempel simbol daur ulang berhak cipta/teks kampanye palsu"
            ),
            keywords = listOf(
                "earth day", "sustainability", "eco friendly", "esg", "green energy", "recycled",
                "bamboo", "leaf", "organic", "nature", "minimal", "climate", "clean energy",
                "packaging", "zero waste", "sage green", "texture", "environment", "botanical"
            ),
            basePromptSubject = "unbranded bamboo container and organic textured recycled paper resting beside fresh dew-covered sage leaf on river stone"
        ),
        MarketNiche(
            id = "mothers_day_warm",
            title = "Mother's Day & Keluarga Hangat",
            subtitle = "Nuansa rumahan cerah, bunga chamomile, & hadiah kertas artisan.",
            categoryId = 12,
            demandScore = 84,
            competition = MarketCompetitionLevel.LOW,
            format = MarketFormat.PHOTO,
            targetMonths = listOf(5),
            isPro = true,
            peakEventLabel = "Hari Ibu Internasional",
            buyerUseCase = "Promo florist, kue artisan, perlengkapan rumah, & ucapan perusahaan.",
            antiSimilarAngles = listOf(
                "Buket bunga liar pastel dibungkus kertas cokelat di atas meja sarapan linen",
                "Cangkir keramik buatan tangan hangat dengan bayangan tirai tipis",
                "Kotak hadiah linen krem terikat pita sage dengan area tulis kartu kosong"
            ),
            rejectRisks = listOf(
                "Hindari tulisan 'Happy Mother's Day' yang terdistorsi oleh AI"
            ),
            keywords = listOf(
                "mothers day", "gift", "flowers", "ceramic", "linen", "warm", "home", "family",
                "pastel", "bouquet", "morning", "card", "ribbon", "copy space", "artisan",
                "gratitude", "celebration", "minimal", "cozy", "spring", "sunlight"
            ),
            basePromptSubject = "handmade ceramic teacup beside a pastel wildflower bouquet wrapped in plain kraft paper on sunny linen table"
        ),
        MarketNiche(
            id = "summer_tropical_drink",
            title = "Musim Panas & Minuman Segar",
            subtitle = "Percikan es, irisan citrus, & bayangan kolam biru cerah.",
            categoryId = 7,
            demandScore = 87,
            competition = MarketCompetitionLevel.MEDIUM,
            format = MarketFormat.PHOTO,
            targetMonths = listOf(6, 7, 8),
            isPro = true,
            peakEventLabel = "Summer & Liburan",
            buyerUseCase = "Iklan F&B, biro perjalanan, resort tropis, & campaign sunscreen.",
            antiSimilarAngles = listOf(
                "Close-up gelembung es & irisan jeruk bali di cahaya matahari langsung",
                "Permukaan air kolam pirus jernih dengan pola kaustik tajam dari atas",
                "Topi jerami & botol kaca polos di atas pasir krem dengan bayangan daun palem"
            ),
            rejectRisks = listOf(
                "Periksa bentuk es & pantulan gelas agar terlihat fisika alami"
            ),
            keywords = listOf(
                "summer", "tropical", "refreshing", "citrus", "drink", "ice", "pool", "water",
                "sunlight", "vacation", "resort", "travel", "palm shadow", "turquoise", "beach",
                "bright", "fresh", "glass", "copy space", "minimal", "holiday", "hydration"
            ),
            basePromptSubject = "crystal clear sparkling citrus drink with ice cubes and crisp palm leaf shadow on sunlit limestone ledge"
        ),
        MarketNiche(
            id = "back_to_school_edtech",
            title = "Back to School & EdTech Desk",
            subtitle = "Alat tulis pastel, tablet polos, & konsep belajar digital modern.",
            categoryId = 3,
            demandScore = 81,
            competition = MarketCompetitionLevel.LOW,
            format = MarketFormat.PHOTO,
            targetMonths = listOf(8, 9),
            isPro = true,
            peakEventLabel = "Tahun Ajaran Baru",
            buyerUseCase = "Kampanye kursus online, aplikasi edukasi, toko buku, & laptop promo.",
            antiSimilarAngles = listOf(
                "Flatlay buku catatan polos, pena kayu, & sticky notes pastel di meja putih",
                "Sudut 45° ruang belajar minimalis dengan pencahayaan pagi bersih",
                "Susunan blok warna geometris edukatif bergaya studio modern"
            ),
            rejectRisks = listOf(
                "Pastikan layar tablet/laptop polos atau gradasi abstrak tanpa merek"
            ),
            keywords = listOf(
                "back to school", "education", "edtech", "study", "desk", "notebook", "stationery",
                "minimal", "pastel", "flatlay", "learning", "online course", "student", "workspace",
                "clean", "copy space", "wooden pencil", "organization", "modern", "campus"
            ),
            basePromptSubject = "neat minimalist flatlay of blank linen notebooks, wooden pencils, and pastel stationery with bright daylight shadows"
        ),
        MarketNiche(
            id = "pink_wellness_october",
            title = "Wellness & Awareness Oktober",
            subtitle = "Pita satin pink lembut & tema kesehatan preventif yang penuh empati.",
            categoryId = 15,
            demandScore = 79,
            competition = MarketCompetitionLevel.LOW,
            format = MarketFormat.PHOTO,
            targetMonths = listOf(10),
            isPro = true,
            peakEventLabel = "Kesadaran Kesehatan Okt",
            buyerUseCase = "Rumah sakit, asuransi kesehatan, klinik wanita, & konten edukasi CSR.",
            antiSimilarAngles = listOf(
                "Pita sutra blush melengkung halus di atas permukaan alabaster putih bersih",
                "Kelopak peony pucat berdampingan dengan cangkir teh herbal di cahaya lembut",
                "Gradasi abstrak rose-quartz dan putih tulang yang tenang untuk banner info"
            ),
            rejectRisks = listOf(
                "Hindari klaim medis atau teks poster palsu pada gambar"
            ),
            keywords = listOf(
                "awareness", "wellness", "pink ribbon", "healthcare", "support", "hope", "charity",
                "minimal", "silk", "soft", "pastel", "medical", "prevention", "care", "calm",
                "copy space", "clean", "october", "empathy", "background"
            ),
            basePromptSubject = "soft blush silk ribbon gracefully curved on smooth white alabaster surface with gentle morning rim light"
        ),
        MarketNiche(
            id = "autumn_halloween_cozy",
            title = "Musim Gugur & Halloween Minimal",
            subtitle = "Labu keramik matte, daun maple kering, & estetika interior hangat.",
            categoryId = 8,
            demandScore = 83,
            competition = MarketCompetitionLevel.MEDIUM,
            format = MarketFormat.PHOTO,
            targetMonths = listOf(10, 11),
            isPro = true,
            peakEventLabel = "Autumn & Halloween",
            buyerUseCase = "Promo seasonal kafe, dekor rumah, konten blogger fashion & interior.",
            antiSimilarAngles = listOf(
                "Labu keramik putih & terakota matte minimalis (tanpa wajah seram klise)",
                "Tekstur rajut wol krem dengan cahaya sore jingga dan daun ek kering",
                "Lilin lebah menyala redup di samping bayangan ranting autumn"
            ),
            rejectRisks = listOf(
                "Hindari ilustrasi kartun seram berulang yang membanjiri pasar Oktober"
            ),
            keywords = listOf(
                "autumn", "fall", "halloween", "minimal", "ceramic pumpkin", "cozy", "warm",
                "terracotta", "dried leaves", "wool", "candle", "seasonal", "interior", "rustic",
                "amber", "october", "november", "copy space", "aesthetic", "harvest"
            ),
            basePromptSubject = "matte cream and terracotta ceramic mini pumpkins with dried oak leaves on textured linen under warm autumn light"
        ),
        MarketNiche(
            id = "black_friday_cyber_sale",
            title = "Black Friday & Cyber Sale Stage",
            subtitle = "Panggung hitam obsidian dengan aksen metalik emas/amber untuk diskon.",
            categoryId = 3,
            demandScore = 94,
            competition = MarketCompetitionLevel.HIGH,
            format = MarketFormat.VIDEO_LOOP,
            targetMonths = listOf(11),
            isPro = true,
            peakEventLabel = "Black Friday / 11.11",
            buyerUseCase = "Video iklan countdown diskon, hero marketplace, & banner flash sale.",
            antiSimilarAngles = listOf(
                "Kilau lampu emas menyapu balok obsidian miring dalam loop lambat 60fps",
                "Partikel kaca gelap mengambang di kedalaman kabut neon amber",
                "Garis gelombang metalik hitam-perak untuk template promo korporat"
            ),
            rejectRisks = listOf(
                "Jangan menulis angka '50% OFF' atau 'BLACK FRIDAY' agar lebih fleksibel dibeli"
            ),
            keywords = listOf(
                "black friday", "cyber monday", "sale", "luxury", "dark", "gold", "obsidian",
                "discount", "stage", "podium", "loop", "background", "abstract", "ecommerce",
                "retail", "metallic", "amber", "glossy", "promo", "banner", "motion"
            ),
            basePromptSubject = "sleek matte obsidian geometric blocks with slow shimmering liquid gold rim reflections looping smoothly"
        ),
        MarketNiche(
            id = "christmas_winter_gold",
            title = "Natal, Tahun Baru & Bokeh Emas",
            subtitle = "Ornamen kaca buram, pita beludru zamrud, & bokeh cahaya hangat.",
            categoryId = 8,
            demandScore = 96,
            competition = MarketCompetitionLevel.HIGH,
            format = MarketFormat.VIDEO_LOOP,
            targetMonths = listOf(12, 1),
            isPro = true,
            peakEventLabel = "Natal & Tahun Baru",
            buyerUseCase = "Intro ucapan akhir tahun, kampanye liburan retail, & wallpaper video.",
            antiSimilarAngles = listOf(
                "Bokeh emas champagne bergerak lembut naik seperti kilau kaca kristal",
                "Cabang pinus basah dengan satu bola kaca frosted minimal di latar krem",
                "Pita beludru hijau zamrud melilit kotak polos di meja batu gelap"
            ),
            rejectRisks = listOf(
                "Hindari salju kartun atau kado warna-warni terlalu ramai dalam satu frame"
            ),
            keywords = listOf(
                "christmas", "new year", "holiday", "winter", "bokeh", "gold", "champagne",
                "emerald", "velvet", "ornament", "luxury", "festive", "loop", "background",
                "elegant", "celebration", "gift", "pine", "minimal", "warm light"
            ),
            basePromptSubject = "warm champagne gold floating bokeh spheres fading smoothly across a deep emerald velvet backdrop"
        ),
        MarketNiche(
            id = "glassmorphism_liquid_loop",
            title = "Glassmorphism & Liquid Gradient",
            subtitle = "Gradasi kaca buram pastel-gelap modern untuk UI app & presentasi.",
            categoryId = 8,
            demandScore = 89,
            competition = MarketCompetitionLevel.MEDIUM,
            format = MarketFormat.VIDEO_LOOP,
            targetMonths = emptyList(),
            isPro = true,
            peakEventLabel = "Evergreen",
            buyerUseCase = "Wallpaper hero produk SaaS, layar presentasi Figma, & intro reels estetik.",
            antiSimilarAngles = listOf(
                "Bentuk kaca rib-glass vertikal membiaskan gradasi biru-persik lembut",
                "Blob cair matte lavender dan perak bergerak lambat tanpa sudut tajam",
                "Gelombang sutra iridescent gelap untuk brand kosmetik & teknologi"
            ),
            rejectRisks = listOf(
                "Pastikan transisi warna bebas banding/patahan 8-bit"
            ),
            keywords = listOf(
                "glassmorphism", "gradient", "liquid", "abstract", "loop", "background", "modern",
                "ui", "website", "frosted glass", "pastel", "iridescent", "smooth", "motion",
                "minimal", "aesthetic", "design", "presentation", "clean", "backdrop"
            ),
            basePromptSubject = "ribbed frosted glass panels refracting smooth pastel cyan and warm peach liquid gradients in slow seamless motion"
        ),
        MarketNiche(
            id = "healthcare_wellness_calm",
            title = "Kesehatan Mental & Telemedicine",
            subtitle = "Ruang konsultasi tenang, material alami, & cahaya pagi menyembuhkan.",
            categoryId = 15,
            demandScore = 86,
            competition = MarketCompetitionLevel.LOW,
            format = MarketFormat.PHOTO,
            targetMonths = emptyList(),
            isPro = true,
            peakEventLabel = "Evergreen",
            buyerUseCase = "Aplikasi kesehatan, asuransi, artikel psikologi, & website klinik modern.",
            antiSimilarAngles = listOf(
                "Sudut ruang relaksasi minimalis dengan kursi kayu, tanaman hijau & sinar pagi",
                "Batu zen hangat & handuk linen putih terlipat rapi di atas kayu cemara",
                "Botol kaca amber polos tanpa label di samping cabang eucalyptus segar"
            ),
            rejectRisks = listOf(
                "Jangan menghasilkan stetoskop atau kapsul dengan bentuk tidak masuk akal"
            ),
            keywords = listOf(
                "mental health", "wellness", "healthcare", "calm", "telemedicine", "therapy",
                "mindfulness", "self care", "clinic", "minimal", "eucalyptus", "linen", "morning",
                "serene", "holistic", "medical", "spa", "peaceful", "organic", "copy space"
            ),
            basePromptSubject = "serene minimalist therapy corner with warm oak wood, crisp white linen, and soft morning eucalyptus leaf shadows"
        ),
        MarketNiche(
            id = "skincare_texture_macro",
            title = "Tekstur Skincare & Botanical Macro",
            subtitle = "Sapuan serum, krim gel, & tetesan air jernih berdetail tinggi.",
            categoryId = 2,
            demandScore = 90,
            competition = MarketCompetitionLevel.MEDIUM,
            format = MarketFormat.PHOTO,
            targetMonths = emptyList(),
            isPro = true,
            peakEventLabel = "Evergreen",
            buyerUseCase = "Landing page brand kecantikan, iklan bahan aktif, & majalah skincare.",
            antiSimilarAngles = listOf(
                "Sapuan gel bening dengan mikro-gelembung di kaca putih studio macro",
                "Olesan krim matte krem berbentuk lengkung tajam di permukaan akrilik",
                "Tetesan serum emas transparan meluncur di atas daun lidah buaya segar"
            ),
            rejectRisks = listOf(
                "Cek ketat blur/noise pada area tepi gelembung — sangat cepat ditolak QC"
            ),
            keywords = listOf(
                "skincare", "serum", "cosmetic", "texture", "macro", "cream", "gel", "droplet",
                "beauty", "hydration", "clean beauty", "botanical", "swatch", "glossy", "pure",
                "minimal", "white background", "dermatology", "organic", "moisture", "aesthetic"
            ),
            basePromptSubject = "ultra sharp macro cosmetic serum gel smear with crisp micro air bubbles on pure frosted white glass"
        )
    )

    fun monthName(month1To12: Int): String {
        val idx = (month1To12 - 1).coerceIn(0, 11)
        return MONTH_NAMES_ID[idx]
    }

    fun targetUploadWindowLabel(currentMonth1To12: Int): String {
        val m1 = ((currentMonth1To12 - 1 + 1) % 12) + 1
        val m2 = ((currentMonth1To12 - 1 + 2) % 12) + 1
        return "${monthName(m1)}–${monthName(m2)}"
    }

    fun evaluateWindow(niche: MarketNiche, currentMonth1To12: Int): MarketNicheCardState {
        if (niche.targetMonths.isEmpty()) {
            return MarketNicheCardState(
                niche = niche,
                windowStatus = MarketWindowStatus.EVERGREEN,
                monthsUntilPeak = 0,
                windowLabel = "Larisan Sepanjang Tahun"
            )
        }
        val safeCur = currentMonth1To12.coerceIn(1, 12)
        val bestPeak = niche.targetMonths.minByOrNull { peak ->
            val d = (peak - safeCur + 12) % 12
            if (d == 0) 12 else d
        } ?: safeCur
        val dist = ((bestPeak - safeCur + 12) % 12).let { if (it == 0) 12 else it }
        return when (dist) {
            1, 2 -> MarketNicheCardState(
                niche = niche,
                windowStatus = MarketWindowStatus.UPLOAD_NOW,
                monthsUntilPeak = dist,
                windowLabel = "Puncak ${monthName(bestPeak)} • H-${dist * 30} hr"
            )
            3 -> MarketNicheCardState(
                niche = niche,
                windowStatus = MarketWindowStatus.NEXT_MONTH,
                monthsUntilPeak = dist,
                windowLabel = "Siapkan utk ${monthName(bestPeak)}"
            )
            else -> MarketNicheCardState(
                niche = niche,
                windowStatus = MarketWindowStatus.UPCOMING,
                monthsUntilPeak = dist,
                windowLabel = "Puncak ${monthName(bestPeak)} ($dist bln)"
            )
        }
    }

    fun evaluateAndSortNiches(currentMonth1To12: Int): List<MarketNicheCardState> {
        return CURATED_NICHES
            .map { evaluateWindow(it, currentMonth1To12) }
            .sortedWith(
                compareBy<MarketNicheCardState>(
                    {
                        when (it.windowStatus) {
                            MarketWindowStatus.UPLOAD_NOW -> 0
                            MarketWindowStatus.EVERGREEN -> 1
                            MarketWindowStatus.NEXT_MONTH -> 2
                            MarketWindowStatus.UPCOMING -> 3
                        }
                    },
                    { it.niche.isPro },
                    { -it.niche.demandScore }
                )
            )
    }

    fun filterNiches(
        cards: List<MarketNicheCardState>,
        filter: MarketFilter,
        query: String
    ): List<MarketNicheCardState> {
        val q = query.trim().lowercase(Locale.US)
        return cards.filter { card ->
            val matchesFilter = when (filter) {
                MarketFilter.ALL -> true
                MarketFilter.UPLOAD_NOW -> card.windowStatus == MarketWindowStatus.UPLOAD_NOW
                MarketFilter.LOW_COMP -> card.niche.competition == MarketCompetitionLevel.LOW
                MarketFilter.EVERGREEN -> card.windowStatus == MarketWindowStatus.EVERGREEN
                MarketFilter.VIDEO_LOOP -> card.niche.format == MarketFormat.VIDEO_LOOP
            }
            if (!matchesFilter) return@filter false
            if (q.isBlank()) return@filter true
            card.niche.title.lowercase(Locale.US).contains(q) ||
                card.niche.subtitle.lowercase(Locale.US).contains(q) ||
                card.niche.peakEventLabel.lowercase(Locale.US).contains(q) ||
                card.niche.keywords.any { it.lowercase(Locale.US).contains(q) }
        }
    }

    fun guessCategoryId(topic: String, format: MarketFormat): Int {
        val t = topic.lowercase(Locale.US)
        return when {
            format == MarketFormat.VIDEO_LOOP -> 19
            listOf("coffee", "kopi", "food", "makan", "tea", "teh", "drink", "minum", "citrus", "dessert").any { t.contains(it) } -> 7
            listOf("skincare", "serum", "beauty", "cosmetic", "makeup", "spa", "cream").any { t.contains(it) } -> 2
            listOf("health", "medical", "wellness", "therapy", "clinic", "mental", "yoga").any { t.contains(it) } -> 15
            listOf("eco", "earth", "leaf", "forest", "nature", "plant", "green", "solar", "bamboo").any { t.contains(it) } -> 6
            listOf("business", "office", "corporate", "finance", "sale", "cafe", "sme", "umkm", "ecommerce").any { t.contains(it) } -> 3
            listOf("tech", "ai", "data", "cyber", "neon", "circuit", "digital", "robot", "code").any { t.contains(it) } -> 19
            listOf("travel", "beach", "summer", "resort", "mountain", "vacation").any { t.contains(it) } -> 21
            listOf("ramadan", "eid", "christmas", "natal", "imlek", "lunar", "valentine", "holiday", "background", "abstract", "podium").any { t.contains(it) } -> 8
            else -> 8
        }
    }

    fun sanitizeTopicAndExtractBanned(rawTopic: String): Pair<String, List<String>> {
        var cleaned = rawTopic.trim()
        val removed = mutableListOf<String>()
        for (word in BANNED_WORDS) {
            val regex = Regex("\\b${Regex.escape(word)}\\b", RegexOption.IGNORE_CASE)
            if (regex.containsMatchIn(cleaned)) {
                removed.add(word)
                cleaned = regex.replace(cleaned, " ")
            }
        }
        cleaned = cleaned
            .replace(Regex("[^a-zA-Z0-9\\s\\-,]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned to removed.distinct()
    }

    fun generateBrief(
        rawTopic: String,
        format: MarketFormat,
        buyer: MarketBuyerPersona,
        mood: MarketMoodStyle
    ): GeneratedStockBrief {
        val (sanitized, bannedRemoved) = sanitizeTopicAndExtractBanned(rawTopic)
        val effectiveTopic = sanitized.ifBlank { "minimalist abstract product podium" }
        val topicTokens = effectiveTopic
            .lowercase(Locale.US)
            .split(Regex("[\\s,]+"))
            .map { it.trim() }
            .filter { it.length >= 2 }
            .distinct()

        val categoryId = guessCategoryId(effectiveTopic, format)
        val titleTopic = effectiveTopic.replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString()
        }

        val formatNoun = when (format) {
            MarketFormat.PHOTO -> "Background"
            MarketFormat.ILLUSTRATION -> "Editorial Illustration"
            MarketFormat.VIDEO_LOOP -> "Seamless Loop Motion Background"
        }

        val titles = listOf(
            "$titleTopic, ${mood.label} $formatNoun with Copy Space".take(190),
            "Clean $titleTopic Concept for ${buyer.label} Branding and Marketing".take(190),
            "Minimal $titleTopic Composition, Modern ${if (format == MarketFormat.VIDEO_LOOP) "Video Backdrop" else "Commercial Stock"}".take(190)
        )

        val formatKeywords = when (format) {
            MarketFormat.PHOTO -> listOf("photography", "studio", "depth of field", "realistic", "texture")
            MarketFormat.ILLUSTRATION -> listOf("illustration", "vector style", "graphic", "editorial", "flat")
            MarketFormat.VIDEO_LOOP -> listOf("loop", "motion", "animated", "video background", "seamless", "moving")
        }

        val keywords = buildList {
            addAll(topicTokens)
            addAll(mood.keywordPack)
            addAll(buyer.keywordPack)
            addAll(formatKeywords)
            addAll(listOf("no people", "commercial", "backdrop", "contemporary", "composition"))
        }
            .map { it.lowercase(Locale.US).trim() }
            .filter { kw -> kw.length >= 2 && BANNED_WORDS.none { it.equals(kw, ignoreCase = true) } }
            .distinct()
            .take(40)

        val promptVariants = listOf(
            BriefPromptVariant(
                label = "Konsep 1 • Wide Copy Space",
                angleSummary = "Latar lebar dengan 45% ruang kosong untuk teks pembeli.",
                promptText = "$effectiveTopic, wide horizontal framing with generous clean negative space on the right side for text overlay, ${mood.promptLighting}, ${format.promptTag}, zero text, no logos, no watermarks"
            ),
            BriefPromptVariant(
                label = "Konsep 2 • Flatlay / Top-Down",
                angleSummary = "Sudut 90° dari atas — aman dari deteksi Similar Content.",
                promptText = "$effectiveTopic arranged harmoniously from a crisp 90-degree overhead flatlay perspective, balanced geometric spacing, ${mood.promptLighting}, ${format.promptTag}, unbranded props, no text"
            ),
            BriefPromptVariant(
                label = "Konsep 3 • Macro Texture Detail",
                angleSummary = "Close-up detail tekstur untuk variasi portofolio bernilai tinggi.",
                promptText = "close-up macro detail focusing on tactile surface textures of $effectiveTopic, shallow optical depth, ${mood.promptLighting}, ${format.promptTag}, clean edges, zero artifacts, no text"
            )
        )

        val antiSimilarTips = listOf(
            "Ubah sudut kamera & proporsi ruang kosong pada tiap file (wide, flatlay, macro).",
            "Upload maksimal 1 file terbaik per konsep — hindari 5 variasi warna objek sama.",
            "Cek semua hasil di tab QC StockRender sebelum ekspor CSV & upload."
        )

        var score = 68
        if (topicTokens.size >= 3) score += 12 else if (topicTokens.size == 2) score += 6
        if (bannedRemoved.isEmpty()) score += 10 else score -= (bannedRemoved.size * 4).coerceAtMost(12)
        if (keywords.size >= 25) score += 10
        score = score.coerceIn(35, 100)

        return GeneratedStockBrief(
            topic = effectiveTopic,
            format = format,
            buyer = buyer,
            mood = mood,
            categoryId = categoryId,
            titles = titles,
            keywords = keywords,
            promptVariants = promptVariants,
            antiSimilarTips = antiSimilarTips,
            bannedWordsRemoved = bannedRemoved,
            readinessScore = score
        )
    }

    fun buildQcWinnersCsv(
        reports: List<QcAssetReport>,
        metadataPack: AppliedMetadataPack?,
        maxRows: Int
    ): Pair<String, Int> {
        val eligible = reports.filter { rep ->
            rep.verdict == QcVerdict.READY ||
                (rep.verdict == QcVerdict.CHECK && rep.clusterId == null) ||
                (rep.clusterId != null && rep.isClusterWinner && rep.verdict != QcVerdict.REJECT_RISK)
        }.sortedByDescending { it.qualityScore }
            .take(maxRows.coerceAtLeast(1))

        val sb = StringBuilder()
        sb.appendLine("Filename,Title,Keywords,Category,Releases")
        eligible.forEachIndexed { idx, rep ->
            val safeName = rep.displayName
                .trim()
                .replace(Regex("[^a-zA-Z0-9._\\-\\s]"), "")
                .replace(Regex("\\s+"), "_")
                .ifBlank { "asset_${idx + 1}.jpg" }
            val defaultTitle = safeName.substringBeforeLast('.').replace('_', ' ').replace('-', ' ')
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
            val title = metadataPack?.title?.takeIf { it.isNotBlank() }?.let { base ->
                if (eligible.size > 1 && idx > 0) "$base (${idx + 1})" else base
            } ?: defaultTitle
            val keywords = metadataPack?.keywords.orEmpty()
            val category = (metadataPack?.categoryId ?: 8).coerceIn(1, 21)
            sb.appendLine("${csvEscape(safeName)},${csvEscape(title)},${csvEscape(keywords)},$category,")
        }
        return sb.toString() to eligible.size
    }

    private fun csvEscape(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        val escaped = value.replace("\"", "\"\"")
        return if (needsQuotes) "\"$escaped\"" else escaped
    }
}

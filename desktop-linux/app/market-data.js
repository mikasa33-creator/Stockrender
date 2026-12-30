/* StockRender Desktop — Data Riset Pasar H-60 & Generator Brief Anti-Similar */
(function () {
  "use strict";

  const MONTH_NAMES_ID = [
    "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
    "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
  ];

  const BANNED_WORDS = [
    "ai generated", "midjourney", "chatgpt", "dall-e", "dalle", "stable diffusion",
    "adobe stock", "shutterstock", "getty", "istock", "unsplash",
    "copyright", "trademark", "watermark", "free", "best", "cheap", "viral",
    "4k", "8k", "hd", "uhd", "high quality", "ultra sharp", "trending",
    "iphone", "apple", "samsung", "nike", "adidas", "coca cola", "disney",
    "marvel", "lego", "tesla", "gucci", "rolex", "google", "instagram", "tiktok"
  ];

  const ADOBE_CATEGORIES = {
    2: "Beauty & Fashion",
    3: "Business",
    6: "Environment",
    7: "Food",
    8: "Graphic Resources",
    12: "Lifestyle",
    15: "Science / Healthcare",
    16: "Social Issues",
    19: "Technology",
    21: "Travel"
  };

  const BUYER_PERSONAS = [
    { id: "DESIGNER", label: "Desainer", keywordPack: ["copy space", "mockup", "banner", "background", "layout", "branding", "template"] },
    { id: "SME_SOCIAL", label: "UMKM & Sosmed", keywordPack: ["social media", "promotion", "marketing", "small business", "story", "modern", "clean"] },
    { id: "CORPORATE", label: "Korporat", keywordPack: ["corporate", "business", "presentation", "professional", "finance", "strategy", "trust"] },
    { id: "WEB_UI", label: "Web & UI", keywordPack: ["website", "hero background", "digital", "interface", "technology", "abstract", "minimal"] }
  ];

  const MOOD_STYLES = [
    { id: "MINIMAL_CLEAN", label: "Minimalis Cerah", promptLighting: "soft diffused daylight, airy negative space, clean neutral surfaces", keywordPack: ["minimal", "minimalist", "bright", "clean", "white", "airy", "negative space"] },
    { id: "LUXURY_DARK", label: "Mewah Gelap", promptLighting: "dramatic rim lighting, deep matte shadows, subtle warm gold specular highlights", keywordPack: ["luxury", "dark", "elegant", "premium", "gold", "dramatic", "moody"] },
    { id: "PASTEL_SOFT", label: "Pastel Lembut", promptLighting: "gentle studio softbox lighting, soft pastel color harmony, smooth gradients", keywordPack: ["pastel", "soft", "gentle", "calm", "aesthetic", "dreamy", "gradient"] },
    { id: "NEON_TECH", label: "Neon Tech", promptLighting: "volumetric cyan and amber rim glow, futuristic dark studio depth, crisp reflections", keywordPack: ["futuristic", "neon", "tech", "glow", "cyber", "modern", "digital"] },
    { id: "NATURAL_WARM", label: "Natural Hangat", promptLighting: "golden hour warm sunlight, organic shadows, authentic tactile materials", keywordPack: ["warm", "organic", "natural", "sunlight", "authentic", "earth tone", "cozy"] }
  ];

  const FORMATS = [
    { id: "PHOTO", label: "Foto 4K", promptTag: "editorial commercial stock photography, natural optical depth" },
    { id: "ILLUSTRATION", label: "Ilustrasi", promptTag: "clean modern commercial illustration, cohesive palette, crisp vector-like edges" },
    { id: "VIDEO_LOOP", label: "Video Loop", promptTag: "seamless looping abstract motion background, smooth cinematic movement, Rec.709 color" }
  ];

  const CURATED_NICHES = [
    {
      id: "ramadan_eid_luxury",
      title: "Ramadan & Eid Luxury Copy Space",
      subtitle: "Lentera minimalis, siluet lengkung, ruang teks kosong untuk promo brand.",
      categoryId: 8, demandScore: 95, competition: "MEDIUM", format: "PHOTO",
      targetMonths: [2, 3, 4], peakEventLabel: "Ramadan & Idul Fitri",
      buyerUseCase: "Banner diskon, kartu ucapan perusahaan, background feed brand Muslim & retail.",
      antiSimilarAngles: [
        "Macro tekstur kuningan lentera dengan bokeh hangat di sisi kanan",
        "Flatlay kurma, teh mint, & pita linen cream dari sudut top-down 90°",
        "Arsitektur lengkung plaster putih dengan bayangan matahari sore (tanpa teks)"
      ],
      rejectRisks: [
        "Hindari teks kaligrafi AI yang huruf Arabnya rusak/acak",
        "Jangan ulangi satu posisi lentera dengan 5 variasi warna saja"
      ],
      keywords: ["ramadan", "eid", "eid mubarak", "islamic", "lantern", "crescent", "copy space", "background", "luxury", "gold", "arch", "shadow", "minimalist", "greeting", "banner", "elegant", "warm", "middle eastern", "holiday", "celebration", "spirituality", "festive", "cream", "podium", "decor", "flatlay"],
      basePromptSubject: "minimalist sculptural brass lantern beside a matte cream plaster arch and soft palm leaf shadows"
    },
    {
      id: "product_podium_empty",
      title: "Podium Produk & Mockup Bayangan",
      subtitle: "Panggung kosong batu travertine / kaca untuk kosmetik & UMKM.",
      categoryId: 8, demandScore: 92, competition: "LOW", format: "PHOTO",
      targetMonths: [], peakEventLabel: "Evergreen",
      buyerUseCase: "Placeholder produk skincare, parfum, minuman botol, dan mockup landing page.",
      antiSimilarAngles: [
        "Podium silinder batu travertine dengan sinar matahari diagonal pagi",
        "Panggung kaca akrilik buram di atas riak air jernih minimalis",
        "Sudut rendah dramatis podium beton gelap dengan cahaya rim hangat"
      ],
      rejectRisks: [
        "Pastikan permukaan podium rata & bebas artefak tekstur aneh",
        "Jangan menaruh botol berlabel palsu atau teks gibberish"
      ],
      keywords: ["podium", "stage", "pedestal", "product display", "mockup", "empty", "travertine", "stone", "minimalist", "shadow", "sunlight", "cosmetic", "skincare", "stand", "copy space", "background", "beige", "neutral", "clean", "studio", "platform", "branding", "showcase", "modern", "organic", "aesthetic"],
      basePromptSubject: "empty matte travertine cylinder product display podium on textured limestone with diagonal window shadows"
    },
    {
      id: "clean_ai_data_loop",
      title: "Loop Data AI & Jaringan Bersih",
      subtitle: "Motion background abstrak untuk intro presentasi teknologi & SaaS.",
      categoryId: 19, demandScore: 91, competition: "LOW", format: "VIDEO_LOOP",
      targetMonths: [], peakEventLabel: "Evergreen",
      buyerUseCase: "Video background presentasi startup, YouTube tech explainer, & hero website.",
      antiSimilarAngles: [
        "Garis gelombang optik biru-cyan tipis mengalir horizontal lembut",
        "Grid titik geometris monokrom gelap berdenyut sinkron 60fps",
        "Pita kaca transparan bergerak diagonal di atas gradasi navy dalam"
      ],
      rejectRisks: [
        "Hindari banding gradasi kasar (pakai bitrate tinggi & grain halus)",
        "Jaga transisi loop tetap mulus tanpa lonjakan frame akhir ke awal"
      ],
      keywords: ["technology", "abstract", "data", "network", "ai", "digital", "loop", "background", "motion", "futuristic", "science", "wave", "grid", "cyan", "dark", "modern", "cyber", "connection", "flow", "minimal", "corporate", "presentation", "clean", "energy", "circuit", "analytics"],
      basePromptSubject: "minimal seamless looping abstract flowing data wave lines on deep midnight slate background"
    },
    {
      id: "sea_sme_cafe",
      title: "UMKM & Kafe Asia Tenggara",
      subtitle: "Suasana kopi artisan, meja kasir modern, & kemasan ramah lingkungan lokal.",
      categoryId: 3, demandScore: 88, competition: "LOW", format: "PHOTO",
      targetMonths: [], peakEventLabel: "Evergreen",
      buyerUseCase: "Artikel bisnis lokal, promo fintech, aplikasi kasir, dan brand F&B regional.",
      antiSimilarAngles: [
        "Close-up tangan menuang es kopi gula aren di meja kayu kafe tropis",
        "Sudut lebar interior kedai kopi modern pagi hari dengan ruang kosong teks",
        "Kemasan paper bag cokelat polos tanpa merek di rak kayu artisan"
      ],
      rejectRisks: [
        "Hindari jari/tangan cacat pada pose menuang kopi atau memegang HP",
        "Pastikan gelas & kemasan 100% tanpa logo merek asli"
      ],
      keywords: ["cafe", "coffee shop", "small business", "southeast asia", "artisan", "iced coffee", "wooden table", "barista", "startup", "packaging", "kraft paper", "eco friendly", "local business", "minimal", "morning light", "tropical", "interior", "hospitality", "counter", "retail", "modern", "authentic", "beverage", "entrepreneur"],
      basePromptSubject: "minimalist unbranded kraft coffee packaging and iced palm sugar latte on warm teak wood table in tropical morning light"
    },
    {
      id: "lunar_new_year",
      title: "Lunar New Year Modern Merah-Emas",
      subtitle: "Siluet lampion kertas & kelopak plum modern tanpa teks karakter.",
      categoryId: 8, demandScore: 90, competition: "MEDIUM", format: "ILLUSTRATION",
      targetMonths: [1, 2], peakEventLabel: "Imlek / Spring Festival",
      buyerUseCase: "Banner promo e-commerce, amplop digital, undangan acara corporate Asia.",
      antiSimilarAngles: [
        "Komposisi vertikal kertas potong berlapis (paper-cut) merah marun & emas",
        "Ranting bunga plum minimal di sudut kiri dengan area kosong luas di kanan",
        "Tekstur sutra merah gelap dengan garis gelombang tinta emas tipis"
      ],
      rejectRisks: [
        "Jangan menghasilkan huruf Mandarin acak yang tidak bermakna",
        "Hindari ornamen naga yang terlalu mirip dalam satu batch upload"
      ],
      keywords: ["lunar new year", "chinese new year", "spring festival", "red", "gold", "lantern", "paper cut", "oriental", "holiday", "celebration", "blossom", "silk", "luxury", "copy space", "banner", "minimal", "pattern", "tradition", "festive", "asian", "background", "decoration", "elegant", "wave", "greeting"],
      basePromptSubject: "layered crimson and brushed gold paper-cut festive lantern silhouette with delicate plum blossom branch and generous copy space"
    },
    {
      id: "valentine_minimal",
      title: "Valentine Minimalis Elegan",
      subtitle: "Palet blush, linen, & kaca tanpa ikon hati klise murahan.",
      categoryId: 12, demandScore: 82, competition: "MEDIUM", format: "PHOTO",
      targetMonths: [2], peakEventLabel: "Hari Valentine",
      buyerUseCase: "Promo parfum, cokelat artisan, restoran romantis, & kartu ucapan modern.",
      antiSimilarAngles: [
        "Bunga mawar kering pastel di atas kain sutra dengan cahaya jendela lembut",
        "Pita satin burgundy melingkari amplop kertas tekstur polos tanpa tulisan",
        "Bayangan kaca berpola lembut pada permukaan marmer blush hangat"
      ],
      rejectRisks: ["Hindari spam balon hati merah 3D yang sudah penuh di Adobe Stock"],
      keywords: ["valentine", "romance", "minimal", "blush", "pastel", "silk", "ribbon", "envelope", "gift", "rose", "shadow", "luxury", "copy space", "elegant", "invitation", "wedding", "anniversary", "love", "feminine", "aesthetic", "flatlay", "soft"],
      basePromptSubject: "delicate dried blush rose beside an unbranded textured cotton envelope and satin ribbon on warm marble"
    },
    {
      id: "womens_day_modern",
      title: "Hari Perempuan & Kepemimpinan",
      subtitle: "Ilustrasi flat editorial & simbol kolaborasi inklusif modern.",
      categoryId: 16, demandScore: 85, competition: "MEDIUM", format: "ILLUSTRATION",
      targetMonths: [3], peakEventLabel: "International Women's Day",
      buyerUseCase: "Kampanye HR perusahaan, konten NGO, blog karier, & poster acara Maret.",
      antiSimilarAngles: [
        "Siluet botanical abstrak ungu-terakota dengan garis wajah monoline minimal",
        "Flatlay jurnal kerja, teh herbal, & bunga mimosa kuning di meja linen",
        "Palet pastel modern dengan simbol tangan saling menopang bergaya editorial"
      ],
      rejectRisks: ["Periksa anatomi jari/wajah jika menampilkan karakter manusia"],
      keywords: ["womens day", "international", "empowerment", "equality", "leadership", "diversity", "botanical", "editorial", "pastel", "minimal", "purple", "terracotta", "community", "strength", "illustration", "poster", "banner", "copy space", "support", "growth"],
      basePromptSubject: "editorial minimalist botanical illustration with warm terracotta, lilac, and cream organic shapes and generous text area"
    },
    {
      id: "earth_day_eco",
      title: "Earth Day & Eco Packaging",
      subtitle: "Material daur ulang, daun tropis, & energi bersih untuk laporan ESG.",
      categoryId: 6, demandScore: 89, competition: "LOW", format: "PHOTO",
      targetMonths: [4], peakEventLabel: "Earth Day / ESG",
      buyerUseCase: "Laporan sustainability perusahaan, website energi hijau, & brand organik.",
      antiSimilarAngles: [
        "Macro serat kertas daur ulang hijau sage dengan embun daun segar",
        "Panel surya bersih dilihat dari sudut arsitektural langit pagi",
        "Komposisi wadah bambu dan sabun batang organik di atas batu sungai"
      ],
      rejectRisks: ["Jangan menempel simbol daur ulang berhak cipta/teks kampanye palsu"],
      keywords: ["earth day", "sustainability", "eco friendly", "esg", "green energy", "recycled", "bamboo", "leaf", "organic", "nature", "minimal", "climate", "clean energy", "packaging", "zero waste", "sage green", "texture", "environment", "botanical"],
      basePromptSubject: "unbranded bamboo container and organic textured recycled paper resting beside fresh dew-covered sage leaf on river stone"
    },
    {
      id: "mothers_day_warm",
      title: "Mother's Day & Keluarga Hangat",
      subtitle: "Nuansa rumahan cerah, bunga chamomile, & hadiah kertas artisan.",
      categoryId: 12, demandScore: 84, competition: "LOW", format: "PHOTO",
      targetMonths: [5], peakEventLabel: "Hari Ibu Internasional",
      buyerUseCase: "Promo florist, kue artisan, perlengkapan rumah, & ucapan perusahaan.",
      antiSimilarAngles: [
        "Buket bunga liar pastel dibungkus kertas cokelat di atas meja sarapan linen",
        "Cangkir keramik buatan tangan hangat dengan bayangan tirai tipis",
        "Kotak hadiah linen krem terikat pita sage dengan area tulis kartu kosong"
      ],
      rejectRisks: ["Hindari tulisan 'Happy Mother's Day' yang terdistorsi oleh AI"],
      keywords: ["mothers day", "gift", "flowers", "ceramic", "linen", "warm", "home", "family", "pastel", "bouquet", "morning", "card", "ribbon", "copy space", "artisan", "gratitude", "celebration", "minimal", "cozy", "spring", "sunlight"],
      basePromptSubject: "handmade ceramic teacup beside a pastel wildflower bouquet wrapped in plain kraft paper on sunny linen table"
    },
    {
      id: "summer_tropical_drink",
      title: "Musim Panas & Minuman Segar",
      subtitle: "Percikan es, irisan citrus, & bayangan kolam biru cerah.",
      categoryId: 7, demandScore: 87, competition: "MEDIUM", format: "PHOTO",
      targetMonths: [6, 7, 8], peakEventLabel: "Summer & Liburan",
      buyerUseCase: "Iklan F&B, biro perjalanan, resort tropis, & campaign sunscreen.",
      antiSimilarAngles: [
        "Close-up gelembung es & irisan jeruk bali di cahaya matahari langsung",
        "Permukaan air kolam pirus jernih dengan pola kaustik tajam dari atas",
        "Topi jerami & botol kaca polos di atas pasir krem dengan bayangan daun palem"
      ],
      rejectRisks: ["Periksa bentuk es & pantulan gelas agar terlihat fisika alami"],
      keywords: ["summer", "tropical", "refreshing", "citrus", "drink", "ice", "pool", "water", "sunlight", "vacation", "resort", "travel", "palm shadow", "turquoise", "beach", "bright", "fresh", "glass", "copy space", "minimal", "holiday", "hydration"],
      basePromptSubject: "crystal clear sparkling citrus drink with ice cubes and crisp palm leaf shadow on sunlit limestone ledge"
    },
    {
      id: "back_to_school_edtech",
      title: "Back to School & EdTech Desk",
      subtitle: "Alat tulis pastel, tablet polos, & konsep belajar digital modern.",
      categoryId: 3, demandScore: 81, competition: "LOW", format: "PHOTO",
      targetMonths: [8, 9], peakEventLabel: "Tahun Ajaran Baru",
      buyerUseCase: "Kampanye kursus online, aplikasi edukasi, toko buku, & laptop promo.",
      antiSimilarAngles: [
        "Flatlay buku catatan polos, pena kayu, & sticky notes pastel di meja putih",
        "Sudut 45° ruang belajar minimalis dengan pencahayaan pagi bersih",
        "Susunan blok warna geometris edukatif bergaya studio modern"
      ],
      rejectRisks: ["Pastikan layar tablet/laptop polos atau gradasi abstrak tanpa merek"],
      keywords: ["back to school", "education", "edtech", "study", "desk", "notebook", "stationery", "minimal", "pastel", "flatlay", "learning", "online course", "student", "workspace", "clean", "copy space", "wooden pencil", "organization", "modern", "campus"],
      basePromptSubject: "neat minimalist flatlay of blank linen notebooks, wooden pencils, and pastel stationery with bright daylight shadows"
    },
    {
      id: "pink_wellness_october",
      title: "Wellness & Awareness Oktober",
      subtitle: "Pita satin pink lembut & tema kesehatan preventif yang penuh empati.",
      categoryId: 15, demandScore: 79, competition: "LOW", format: "PHOTO",
      targetMonths: [10], peakEventLabel: "Kesadaran Kesehatan Okt",
      buyerUseCase: "Rumah sakit, asuransi kesehatan, klinik wanita, & konten edukasi CSR.",
      antiSimilarAngles: [
        "Pita sutra blush melengkung halus di atas permukaan alabaster putih bersih",
        "Kelopak peony pucat berdampingan dengan cangkir teh herbal di cahaya lembut",
        "Gradasi abstrak rose-quartz dan putih tulang yang tenang untuk banner info"
      ],
      rejectRisks: ["Hindari klaim medis atau teks poster palsu pada gambar"],
      keywords: ["awareness", "wellness", "pink ribbon", "healthcare", "support", "hope", "charity", "minimal", "silk", "soft", "pastel", "medical", "prevention", "care", "calm", "copy space", "clean", "october", "empathy", "background"],
      basePromptSubject: "soft blush silk ribbon gracefully curved on smooth white alabaster surface with gentle morning rim light"
    },
    {
      id: "autumn_halloween_cozy",
      title: "Musim Gugur & Halloween Minimal",
      subtitle: "Labu keramik matte, daun maple kering, & estetika interior hangat.",
      categoryId: 8, demandScore: 83, competition: "MEDIUM", format: "PHOTO",
      targetMonths: [10, 11], peakEventLabel: "Autumn & Halloween",
      buyerUseCase: "Promo seasonal kafe, dekor rumah, konten blogger fashion & interior.",
      antiSimilarAngles: [
        "Labu keramik putih & terakota matte minimalis (tanpa wajah seram klise)",
        "Tekstur rajut wol krem dengan cahaya sore jingga dan daun ek kering",
        "Lilin lebah menyala redup di samping bayangan ranting autumn"
      ],
      rejectRisks: ["Hindari ilustrasi kartun seram berulang yang membanjiri pasar Oktober"],
      keywords: ["autumn", "fall", "halloween", "minimal", "ceramic pumpkin", "cozy", "warm", "terracotta", "dried leaves", "wool", "candle", "seasonal", "interior", "rustic", "amber", "october", "november", "copy space", "aesthetic", "harvest"],
      basePromptSubject: "matte cream and terracotta ceramic mini pumpkins with dried oak leaves on textured linen under warm autumn light"
    },
    {
      id: "black_friday_cyber_sale",
      title: "Black Friday & Cyber Sale Stage",
      subtitle: "Panggung hitam obsidian dengan aksen metalik emas/amber untuk diskon.",
      categoryId: 3, demandScore: 94, competition: "HIGH", format: "VIDEO_LOOP",
      targetMonths: [11], peakEventLabel: "Black Friday / 11.11",
      buyerUseCase: "Video iklan countdown diskon, hero marketplace, & banner flash sale.",
      antiSimilarAngles: [
        "Kilau lampu emas menyapu balok obsidian miring dalam loop lambat 60fps",
        "Partikel kaca gelap mengambang di kedalaman kabut neon amber",
        "Garis gelombang metalik hitam-perak untuk template promo korporat"
      ],
      rejectRisks: ["Jangan menulis angka '50% OFF' atau 'BLACK FRIDAY' agar lebih fleksibel dibeli"],
      keywords: ["black friday", "cyber monday", "sale", "luxury", "dark", "gold", "obsidian", "discount", "stage", "podium", "loop", "background", "abstract", "ecommerce", "retail", "metallic", "amber", "glossy", "promo", "banner", "motion"],
      basePromptSubject: "sleek matte obsidian geometric blocks with slow shimmering liquid gold rim reflections looping smoothly"
    },
    {
      id: "christmas_winter_gold",
      title: "Natal, Tahun Baru & Bokeh Emas",
      subtitle: "Ornamen kaca buram, pita beludru zamrud, & bokeh cahaya hangat.",
      categoryId: 8, demandScore: 96, competition: "HIGH", format: "VIDEO_LOOP",
      targetMonths: [12, 1], peakEventLabel: "Natal & Tahun Baru",
      buyerUseCase: "Intro ucapan akhir tahun, kampanye liburan retail, & wallpaper video.",
      antiSimilarAngles: [
        "Bokeh emas champagne bergerak lembut naik seperti kilau kaca kristal",
        "Cabang pinus basah dengan satu bola kaca frosted minimal di latar krem",
        "Pita beludru hijau zamrud melilit kotak polos di meja batu gelap"
      ],
      rejectRisks: ["Hindari salju kartun atau kado warna-warni terlalu ramai dalam satu frame"],
      keywords: ["christmas", "new year", "holiday", "winter", "bokeh", "gold", "champagne", "emerald", "velvet", "ornament", "luxury", "festive", "loop", "background", "elegant", "celebration", "gift", "pine", "minimal", "warm light"],
      basePromptSubject: "warm champagne gold floating bokeh spheres fading smoothly across a deep emerald velvet backdrop"
    },
    {
      id: "glassmorphism_liquid_loop",
      title: "Glassmorphism & Liquid Gradient",
      subtitle: "Gradasi kaca buram pastel-gelap modern untuk UI app & presentasi.",
      categoryId: 8, demandScore: 89, competition: "MEDIUM", format: "VIDEO_LOOP",
      targetMonths: [], peakEventLabel: "Evergreen",
      buyerUseCase: "Wallpaper hero produk SaaS, layar presentasi Figma, & intro reels estetik.",
      antiSimilarAngles: [
        "Bentuk kaca rib-glass vertikal membiaskan gradasi biru-persik lembut",
        "Blob cair matte lavender dan perak bergerak lambat tanpa sudut tajam",
        "Gelombang sutra iridescent gelap untuk brand kosmetik & teknologi"
      ],
      rejectRisks: ["Pastikan transisi warna bebas banding/patahan 8-bit"],
      keywords: ["glassmorphism", "gradient", "liquid", "abstract", "loop", "background", "modern", "ui", "website", "frosted glass", "pastel", "iridescent", "smooth", "motion", "minimal", "aesthetic", "design", "presentation", "clean", "backdrop"],
      basePromptSubject: "ribbed frosted glass panels refracting smooth pastel cyan and warm peach liquid gradients in slow seamless motion"
    },
    {
      id: "healthcare_wellness_calm",
      title: "Kesehatan Mental & Telemedicine",
      subtitle: "Ruang konsultasi tenang, material alami, & cahaya pagi menyembuhkan.",
      categoryId: 15, demandScore: 86, competition: "LOW", format: "PHOTO",
      targetMonths: [], peakEventLabel: "Evergreen",
      buyerUseCase: "Aplikasi kesehatan, asuransi, artikel psikologi, & website klinik modern.",
      antiSimilarAngles: [
        "Sudut ruang relaksasi minimalis dengan kursi kayu, tanaman hijau & sinar pagi",
        "Batu zen hangat & handuk linen putih terlipat rapi di atas kayu cemara",
        "Botol kaca amber polos tanpa label di samping cabang eucalyptus segar"
      ],
      rejectRisks: ["Jangan menghasilkan stetoskop atau kapsul dengan bentuk tidak masuk akal"],
      keywords: ["mental health", "wellness", "healthcare", "calm", "telemedicine", "therapy", "mindfulness", "self care", "clinic", "minimal", "eucalyptus", "linen", "morning", "serene", "holistic", "medical", "spa", "peaceful", "organic", "copy space"],
      basePromptSubject: "serene minimalist therapy corner with warm oak wood, crisp white linen, and soft morning eucalyptus leaf shadows"
    },
    {
      id: "skincare_texture_macro",
      title: "Tekstur Skincare & Botanical Macro",
      subtitle: "Sapuan serum, krim gel, & tetesan air jernih berdetail tinggi.",
      categoryId: 2, demandScore: 90, competition: "MEDIUM", format: "PHOTO",
      targetMonths: [], peakEventLabel: "Evergreen",
      buyerUseCase: "Landing page brand kecantikan, iklan bahan aktif, & majalah skincare.",
      antiSimilarAngles: [
        "Sapuan gel bening dengan mikro-gelembung di kaca putih studio macro",
        "Olesan krim matte krem berbentuk lengkung tajam di permukaan akrilik",
        "Tetesan serum emas transparan meluncur di atas daun lidah buaya segar"
      ],
      rejectRisks: ["Cek ketat blur/noise pada area tepi gelembung — sangat cepat ditolak QC"],
      keywords: ["skincare", "serum", "cosmetic", "texture", "macro", "cream", "gel", "droplet", "beauty", "hydration", "clean beauty", "botanical", "swatch", "glossy", "pure", "minimal", "white background", "dermatology", "organic", "moisture", "aesthetic"],
      basePromptSubject: "ultra sharp macro cosmetic serum gel smear with crisp micro air bubbles on pure frosted white glass"
    }
  ];

  function monthName(m) {
    return MONTH_NAMES_ID[Math.max(0, Math.min(11, m - 1))];
  }

  function targetUploadWindowLabel(curMonth) {
    const m1 = ((curMonth - 1 + 1) % 12) + 1;
    const m2 = ((curMonth - 1 + 2) % 12) + 1;
    return `${monthName(m1)}–${monthName(m2)}`;
  }

  function evaluateWindow(niche, curMonth) {
    if (!niche.targetMonths.length) {
      return { niche, windowStatus: "EVERGREEN", monthsUntilPeak: 0, windowLabel: "Larisan Sepanjang Tahun" };
    }
    const safeCur = Math.max(1, Math.min(12, curMonth));
    let bestPeak = safeCur;
    let bestDist = 13;
    for (const peak of niche.targetMonths) {
      const d = (peak - safeCur + 12) % 12 || 12;
      if (d < bestDist) {
        bestDist = d;
        bestPeak = peak;
      }
    }
    if (bestDist <= 2) {
      return { niche, windowStatus: "UPLOAD_NOW", monthsUntilPeak: bestDist, windowLabel: `Puncak ${monthName(bestPeak)} • H-${bestDist * 30} hr` };
    }
    if (bestDist === 3) {
      return { niche, windowStatus: "NEXT_MONTH", monthsUntilPeak: bestDist, windowLabel: `Siapkan utk ${monthName(bestPeak)}` };
    }
    return { niche, windowStatus: "UPCOMING", monthsUntilPeak: bestDist, windowLabel: `Puncak ${monthName(bestPeak)} (${bestDist} bln)` };
  }

  function evaluateAndSortNiches(curMonth) {
    const rank = { UPLOAD_NOW: 0, EVERGREEN: 1, NEXT_MONTH: 2, UPCOMING: 3 };
    return CURATED_NICHES
      .map((n) => evaluateWindow(n, curMonth))
      .sort((a, b) => (rank[a.windowStatus] - rank[b.windowStatus]) || (b.niche.demandScore - a.niche.demandScore));
  }

  function escapeRegExp(s) {
    return s.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
  }

  function sanitizeTopic(raw) {
    let cleaned = String(raw || "").trim();
    const removed = [];
    for (const word of BANNED_WORDS) {
      const re = new RegExp(`\\b${escapeRegExp(word)}\\b`, "gi");
      if (re.test(cleaned)) {
        removed.push(word);
        cleaned = cleaned.replace(re, " ");
      }
    }
    cleaned = cleaned.replace(/[^a-zA-Z0-9\s\-,]/g, " ").replace(/\s+/g, " ").trim();
    return { cleaned, removed: [...new Set(removed)] };
  }

  function guessCategoryId(topic, formatId) {
    const t = topic.toLowerCase();
    if (formatId === "VIDEO_LOOP") return 19;
    if (["coffee", "kopi", "food", "makan", "tea", "teh", "drink", "minum", "citrus", "dessert"].some((w) => t.includes(w))) return 7;
    if (["skincare", "serum", "beauty", "cosmetic", "makeup", "spa", "cream"].some((w) => t.includes(w))) return 2;
    if (["health", "medical", "wellness", "therapy", "clinic", "mental", "yoga"].some((w) => t.includes(w))) return 15;
    if (["eco", "earth", "leaf", "forest", "nature", "plant", "green", "solar", "bamboo"].some((w) => t.includes(w))) return 6;
    if (["business", "office", "corporate", "finance", "sale", "cafe", "sme", "umkm", "ecommerce"].some((w) => t.includes(w))) return 3;
    if (["tech", "ai", "data", "cyber", "neon", "circuit", "digital", "robot", "code"].some((w) => t.includes(w))) return 19;
    if (["travel", "beach", "summer", "resort", "mountain", "vacation"].some((w) => t.includes(w))) return 21;
    return 8;
  }

  function generateBrief(rawTopic, formatId, buyerId, moodId) {
    const format = FORMATS.find((f) => f.id === formatId) || FORMATS[0];
    const buyer = BUYER_PERSONAS.find((b) => b.id === buyerId) || BUYER_PERSONAS[0];
    const mood = MOOD_STYLES.find((m) => m.id === moodId) || MOOD_STYLES[0];
    const { cleaned, removed } = sanitizeTopic(rawTopic);
    const topic = cleaned || "minimalist abstract product podium";
    const topicTokens = [...new Set(topic.toLowerCase().split(/[\s,]+/).filter((w) => w.length >= 2))];
    const categoryId = guessCategoryId(topic, format.id);
    const titleTopic = topic.charAt(0).toUpperCase() + topic.slice(1);
    const formatNoun = format.id === "PHOTO" ? "Background" : format.id === "ILLUSTRATION" ? "Editorial Illustration" : "Seamless Loop Motion Background";

    const titles = [
      `${titleTopic}, ${mood.label} ${formatNoun} with Copy Space`.slice(0, 190),
      `Clean ${titleTopic} Concept for ${buyer.label} Branding and Marketing`.slice(0, 190),
      `Minimal ${titleTopic} Composition, Modern ${format.id === "VIDEO_LOOP" ? "Video Backdrop" : "Commercial Stock"}`.slice(0, 190)
    ];

    const formatKw = format.id === "PHOTO"
      ? ["photography", "studio", "depth of field", "realistic", "texture"]
      : format.id === "ILLUSTRATION"
        ? ["illustration", "vector style", "graphic", "editorial", "flat"]
        : ["loop", "motion", "animated", "video background", "seamless", "moving"];

    const kwSet = new Set();
    for (const kw of [...topicTokens, ...mood.keywordPack, ...buyer.keywordPack, ...formatKw, "no people", "commercial", "backdrop", "contemporary", "composition"]) {
      const k = kw.toLowerCase().trim();
      if (k.length >= 2 && !BANNED_WORDS.includes(k)) kwSet.add(k);
      if (kwSet.size >= 40) break;
    }
    const keywords = [...kwSet];

    const promptVariants = [
      {
        label: "Konsep 1 • Wide Copy Space",
        angleSummary: "Latar lebar dengan 45% ruang kosong untuk teks pembeli.",
        promptText: `${topic}, wide horizontal framing with generous clean negative space on the right side for text overlay, ${mood.promptLighting}, ${format.promptTag}, zero text, no logos, no watermarks`
      },
      {
        label: "Konsep 2 • Flatlay / Top-Down",
        angleSummary: "Sudut 90° dari atas — aman dari deteksi Similar Content.",
        promptText: `${topic} arranged harmoniously from a crisp 90-degree overhead flatlay perspective, balanced geometric spacing, ${mood.promptLighting}, ${format.promptTag}, unbranded props, no text`
      },
      {
        label: "Konsep 3 • Macro Texture Detail",
        angleSummary: "Close-up detail tekstur untuk variasi portofolio bernilai tinggi.",
        promptText: `close-up macro detail focusing on tactile surface textures of ${topic}, shallow optical depth, ${mood.promptLighting}, ${format.promptTag}, clean edges, zero artifacts, no text`
      }
    ];

    let score = 68;
    score += topicTokens.length >= 3 ? 12 : topicTokens.length === 2 ? 6 : 0;
    score += removed.length === 0 ? 10 : -Math.min(12, removed.length * 4);
    if (keywords.length >= 25) score += 10;
    score = Math.max(35, Math.min(100, score));

    return { topic, format, buyer, mood, categoryId, titles, keywords, promptVariants, bannedWordsRemoved: removed, readinessScore: score };
  }

  function csvEscape(value) {
    const str = String(value == null ? "" : value);
    if (/[",\r\n]/.test(str)) {
      return `"${str.replace(/"/g, '""')}"`;
    }
    return str;
  }

  window.StockRenderMarket = {
    ADOBE_CATEGORIES,
    BUYER_PERSONAS,
    MOOD_STYLES,
    FORMATS,
    monthName,
    targetUploadWindowLabel,
    evaluateAndSortNiches,
    generateBrief,
    csvEscape
  };
})();

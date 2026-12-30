# StockRender

**StockRender** is an Android application built with Kotlin and Jetpack Compose for turning **HTML/CSS/JS animations** into production-ready **MP4 footage** (1080p / 4K UHD) for **Adobe Stock Contributors**.

It includes a live preview, a frame-accurate rendering engine, Adobe Stock compliance checks, a **Gemini AI** animation preset generator, local preset management, and CSV metadata export for batch uploads.

## Key Features

- **HTML-to-MP4 Studio** — Write or import HTML/CSS/JS (including `<canvas>` and CSS keyframe animations) and render directly to MP4 without screen or camera recording.
- **Frame-Accurate Rendering Engine** — Uses an isolated offline WebView sandbox with a deterministic virtual clock (`window.__srStep(timeMs)`), BT.709 YUV420 color conversion, `MediaCodec`, and `MediaMuxer`. Automatically falls back across resolutions (4K → 1080p → 720p) and codecs (HEVC → H.264) based on device capabilities.
- **Gemini AI Animation Generator** — Generate creative HTML/CSS/JS animation concepts and presets through **Firebase AI Logic**, accessible from Studio and Presets. Includes visual style options, live preview, and local collection saving.
- **5 Built-in Royalty-Free Templates** — Start with ready-to-use animation templates, including *Golden Waves* and other abstract and technology-themed visuals.
- **Adobe Stock Compliance Checks** — Automatically checks animation presence, external URLs (blocked by the offline sandbox), duration (5–60 seconds), minimum 1080p resolution, bitrate, silent audio, and file size limit (≤ 3.9 GB).
- **Render History & CSV Metadata Export** — Replay rendered videos with ExoPlayer and manage titles, the 21 official Adobe Stock categories, keywords (5–49), and release status. Share videos or export metadata as `CSV` (`Filename,Title,Keywords,Category,Releases`).
- **Safe Local Storage** — Saves videos to `Movies/StockRender/` through `MediaStore` and shares files using `FileProvider`, without requesting broad storage permissions.
- **Responsive UI** — Supports phones with a bottom navigation bar and tablets/foldables with a navigation rail, using a dark studio-inspired theme.

## HTML Sandbox Security

User-created HTML and AI-generated code run offline through `HtmlSandbox` with strict restrictions:

- External network access is blocked (`blockNetworkLoads = true`).
- Local file access, content providers, DOM storage, databases, and popups are disabled.
- JavaScript dialogs and external URL navigation are blocked.

## Technology Stack

- **Language:** Kotlin
- **UI:** Jetpack Compose & Material 3 (edge-to-edge)
- **Architecture:** MVVM with ViewModel, Coroutines, and StateFlow
- **Local Database:** Room (KSP) for render presets, saved AI animation collections, and render history
- **Video & Media:** `MediaCodec`, `MediaMuxer`, `MediaMetadataRetriever`, and AndroidX Media3 (`ExoPlayer`, `Transformer`)
- **AI:** Firebase AI Logic and Firebase App Check (reCAPTCHA Enterprise for release builds / Debug Provider for debug builds)

## Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt              # Entry point, adaptive navigation, and main dialogs
├── AppCheckHelper.kt            # Firebase App Check configuration (debug/release)
├── data/
│   ├── ai/                      # Firebase AI Logic integration for preset generation
│   ├── local/                   # Room Database, entities, and DAOs
│   ├── model/                   # Render configuration models and built-in HTML templates
│   └── repository/              # Local data access repositories
├── domain/
│   └── AdobeStockCompliance.kt  # Validation rules, file-size estimation, and CSV export
├── ui/
│   ├── components/              # Studio components, HTML monitor, render dialog, AI sheet
│   ├── screens/                 # Studio, Presets, Upscale, and History screens
│   ├── theme/                   # Studio color scheme, typography, and Material 3 theme
│   └── viewmodel/               # Main application state management
└── video/
    ├── HtmlSandbox.kt           # Offline sandbox configuration and virtual clock injection
    ├── HtmlVideoRenderEngine.kt # HTML → YUV420 → MP4 encoding engine
    ├── ShareHelper.kt           # MP4 and CSV sharing through FileProvider
    └── VideoInspector.kt        # Video metadata extraction and history thumbnails
```

## Getting Started

### Requirements

- Latest Android Studio
- JDK 11 or newer
- Android device or emulator with **API 24+** (`minSdk = 24`, `targetSdk = 37`)

### Setup

1. **Clone this repository** and open the project in Android Studio.
2. **Configure Firebase (for Gemini AI features):**
   - Make sure `app/google-services.json` belongs to your Firebase project (package name: `com.aistudio.stockrender.vxkmpq`).
   - Enable **Firebase AI Logic** and **Firebase App Check** in the Firebase Console, then configure `recaptcha_site_key` in your release build resources.
3. **Build and run:**

   ```bash
   ./gradlew assembleDebug
   ```

   You can also launch the app directly using the **Run** button in Android Studio.

> **Note:** Core HTML-to-MP4 rendering, built-in templates, presets, history, and CSV export work fully offline and do not require an internet connection or API key.

## Language Support

English is the default application language. Bahasa Indonesia is also available from the language selector in the Studio screen.

## License & Notes

- Make sure all HTML/CSS/JS animations you create and submit comply with Adobe Stock Contributor policies.
- Never commit private signing keys, credentials, or `.env` files to a public repository.

---

# Dokumentasi Bahasa Indonesia

**StockRender** adalah aplikasi Android berbasis Kotlin dan Jetpack Compose untuk mengubah animasi **HTML/CSS/JS** menjadi footage **MP4** (1080p / 4K UHD) yang siap digunakan untuk **Adobe Stock Contributor**.

## Fitur Utama

- **Studio HTML-ke-MP4:** Tulis atau impor kode HTML/CSS/JS, termasuk animasi Canvas dan CSS keyframes, lalu render langsung menjadi MP4 tanpa rekaman layar atau kamera.
- **Mesin Render Frame-Akurat:** Menggunakan WebView offline terisolasi, jam virtual deterministik, konversi warna BT.709 YUV420, MediaCodec, dan MediaMuxer. Resolusi dan codec dapat turun otomatis sesuai kemampuan perangkat.
- **Generator Animasi Gemini AI:** Membuat konsep dan preset animasi HTML/CSS/JS melalui Firebase AI Logic, dengan pilihan gaya visual, pratinjau, dan penyimpanan koleksi lokal.
- **5 Template Bawaan Bebas Royalti:** Termasuk Gelombang Emas dan beberapa visual abstrak serta teknologi.
- **Pemeriksaan Adobe Stock:** Memeriksa animasi, URL eksternal, durasi 5–60 detik, resolusi minimal 1080p, bitrate, audio senyap, dan batas ukuran file.
- **Riwayat dan Ekspor CSV:** Memutar ulang hasil render, mengelola metadata Adobe Stock, serta membagikan video atau mengekspor CSV.
- **Penyimpanan Lokal:** Video disimpan melalui MediaStore ke folder Movies/StockRender tanpa izin penyimpanan luas.
- **UI Responsif:** Mendukung ponsel, tablet, dan perangkat foldable dengan tema gelap bergaya studio.

## Keamanan Sandbox HTML

Kode HTML pengguna dan hasil AI dijalankan secara offline melalui HtmlSandbox. Akses jaringan eksternal, file lokal, content provider, DOM storage, database, popup, dialog JavaScript, dan navigasi URL eksternal dibatasi.

## Teknologi

- Kotlin, Jetpack Compose, dan Material 3
- MVVM, ViewModel, Coroutines, dan StateFlow
- Room Database
- MediaCodec, MediaMuxer, MediaMetadataRetriever, dan AndroidX Media3
- Firebase AI Logic dan Firebase App Check

## Menjalankan Proyek

1. Clone repositori dan buka dengan Android Studio.
2. Siapkan `app/google-services.json` milik proyek Firebase dengan package name `com.aistudio.stockrender.vxkmpq`.
3. Aktifkan Firebase AI Logic dan Firebase App Check jika ingin menggunakan fitur Gemini AI.
4. Jalankan build:

   ```bash
   ./gradlew assembleDebug
   ```

Fitur inti render, template, preset, riwayat, dan ekspor CSV dapat berjalan offline tanpa API key.

## Dukungan Bahasa

Bahasa Inggris menjadi bahasa default StockRender. Pengguna dapat memilih Bahasa Indonesia melalui menu bahasa pada layar Studio.

## Instalasi di PC Linux

StockRender mendukung pemasangan di PC Linux melalui dua cara:
1. **Aplikasi Desktop Mandiri (Offline, Tanpa Emulator):** Pasang paket `.deb` (Ubuntu/Debian/Mint/Pop!_OS) atau jalankan `desktop-linux/install.sh` untuk semua distro Linux.
2. **APK Android Native via Waydroid:** Jalankan `desktop-linux/install.sh --waydroid <StockRender.apk>` untuk fitur penuh Android (Media3 4K MP4, Color Grading, & Lisensi Pro).

Lihat panduan lengkap di [`desktop-linux/README.md`](desktop-linux/README.md).


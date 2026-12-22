# StockRender

**StockRender** adalah aplikasi Android berbasis Kotlin & Jetpack Compose untuk merender kode animasi **HTML/CSS/JS** menjadi video footage **MP4** (`1080p` / `4K UHD`) yang siap diunggah ke **Adobe Stock Contributor**.

Aplikasi ini dilengkapi pratinjau langsung, mesin render frame-by-frame yang akurat, pengecekan kepatuhan Adobe Stock, generator preset animasi berbasis **Gemini AI**, manajemen preset lokal, serta ekspor metadata **CSV** untuk unggahan batch.

## Fitur Utama

- **Studio HTML-ke-MP4**: Masukkan kode HTML/CSS/JS (termasuk animasi `<canvas>` dan CSS keyframes) lalu render langsung menjadi file video MP4 tanpa rekaman kamera.
- **Mesin Render Frame-Akurat**: Menggunakan `WebView` offline terisolasi dengan jam virtual deterministik (`window.__srStep(timeMs)`), konversi warna BT.709 `YUV420`, `MediaCodec`, dan `MediaMuxer`. Mendukung fallback otomatis resolusi (`4K` → `1080p` → `720p`) dan codec (`HEVC` → `H.264`) sesuai kemampuan perangkat.
- **Generator Animasi AI (Gemini AI)**: Buat ide dan kode preset animasi HTML/CSS/JS kreatif melalui **Firebase AI Logic** langsung dari tab **Studio** maupun **Preset**, lengkap dengan pilihan gaya visual, pratinjau langsung, dan opsi simpan ke koleksi lokal.
- **5 Template Bawaan Bebas Hak Cipta**: Tersedia template animasi siap pakai seperti *Gelombang Emas* dan template abstrak/teknologi lainnya untuk langsung dimodifikasi atau dirender.
- **Cek Kepatuhan Adobe Stock**: Validasi otomatis terhadap keberadaan animasi, URL eksternal (diblokir di sandbox offline), durasi (5–60 detik), resolusi minimal `1080p`, bitrate, audio senyap, dan batas ukuran file (`≤ 3.9 GB`).
- **Riwayat & Ekspor CSV Metadata**: Putar ulang video hasil render dengan ExoPlayer, kelola judul, 21 kategori resmi Adobe Stock, kata kunci (5–49 keyword), dan status rilis, lalu bagikan atau ekspor ke format `CSV` (`Filename,Title,Keywords,Category,Releases`).
- **Penyimpanan Lokal Aman**: File video disimpan ke folder `Movies/StockRender/` melalui `MediaStore`, berbagi file menggunakan `FileProvider`, tanpa meminta izin penyimpanan luas.
- **UI Responsif**: Mendukung layar ponsel (`NavigationBar`) dan tablet/foldable (`NavigationRail`) dengan tema gelap bergaya studio.

## Keamanan Sandbox HTML

Kode HTML buatan pengguna maupun hasil AI dijalankan secara offline melalui `HtmlSandbox` dengan pembatasan ketat:
- Koneksi jaringan eksternal diblokir (`blockNetworkLoads = true`).
- Akses file lokal, content provider, DOM storage, database, dan popup dinonaktifkan.
- Dialog JavaScript dan navigasi URL eksternal diblokir.

## Teknologi

- **Bahasa**: Kotlin
- **UI**: Jetpack Compose & Material 3 (Edge-to-Edge)
- **Arsitektur**: MVVM dengan `ViewModel`, Coroutines, & `StateFlow`
- **Database Lokal**: Room (KSP) untuk preset render, koleksi animasi AI tersimpan, dan riwayat render
- **Video & Media**: `MediaCodec`, `MediaMuxer`, `MediaMetadataRetriever`, dan AndroidX Media3 (`ExoPlayer`, `Transformer`)
- **AI**: Firebase AI Logic & Firebase App Check (reCAPTCHA Enterprise untuk rilis / Debug Provider untuk debug)

## Struktur Proyek

```text
app/src/main/java/com/example/
├── MainActivity.kt              # Titik masuk, navigasi adaptif, dan dialog utama
├── AppCheckHelper.kt            # Konfigurasi Firebase App Check (debug/release)
├── data/
│   ├── ai/                      # Integrasi Firebase AI Logic untuk generator preset
│   ├── local/                   # Room Database, Entity, dan DAO
│   ├── model/                   # Model konfigurasi render & template HTML bawaan
│   └── repository/              # Repository akses data lokal
├── domain/
│   └── AdobeStockCompliance.kt  # Aturan validasi, estimasi ukuran, & ekspor CSV
├── ui/
│   ├── components/              # Komponen Studio, monitor HTML, dialog render, sheet AI
│   ├── screens/                 # Layar Studio, Preset, dan Riwayat
│   ├── theme/                   # Skema warna obsidian studio, tipografi, & tema M3
│   └── viewmodel/               # State management utama aplikasi
└── video/
    ├── HtmlSandbox.kt           # Konfigurasi sandbox offline & injeksi jam virtual
    ├── HtmlVideoRenderEngine.kt # Engine encoding HTML → YUV420 → MP4
    ├── ShareHelper.kt           # Berbagi file MP4 & CSV melalui FileProvider
    └── VideoInspector.kt        # Ekstraksi & cache thumbnail video riwayat
```

## Menjalankan Proyek Secara Lokal

### Prasyarat
- Android Studio terbaru
- JDK 11 atau lebih baru
- Perangkat / emulator Android dengan **API 24+** (`minSdk = 24`, `targetSdk = 37`)

### Langkah Setup
1. **Clone repositori ini** dan buka di Android Studio.
2. **Konfigurasi Firebase (untuk fitur Gemini AI)**:
   - Pastikan file `app/google-services.json` sesuai dengan proyek Firebase Anda (package name `com.aistudio.stockrender.vxkmpq`).
   - Aktifkan **Firebase AI Logic** dan **Firebase App Check** di Firebase Console, lalu sesuaikan `recaptcha_site_key` pada konfigurasi resource build rilis Anda.
3. **Build & Run**:
   ```bash
   ./gradlew assembleDebug
   ```
   atau jalankan langsung dari tombol **Run** di Android Studio.

> **Catatan**: Fitur inti render HTML-ke-MP4, template bawaan, preset, riwayat, dan ekspor CSV berjalan sepenuhnya secara offline tanpa memerlukan koneksi internet atau API key.

## Lisensi & Catatan

- Pastikan setiap kode animasi HTML/CSS/JS yang Anda buat dan unggah mematuhi kebijakan kontributor Adobe Stock.
- Jangan mengunggah keystore privat, kredensial, atau file `.env` ke repositori publik.

# StockRender untuk PC Linux

StockRender sekarang mendukung pemasangan di PC Linux (Ubuntu, Debian, Linux Mint, Pop!_OS, Fedora, Arch Linux) melalui **dua pilihan resmi**:

---

## Pilihan 1 — Aplikasi Desktop Linux Mandiri (Offline, Tanpa Emulator, Full Free)

Versi ini berjalan langsung di Linux (hanya membutuhkan `python3` dan browser modern seperti Chromium/Chrome/Brave/Edge untuk tampilan jendela aplikasi). Semua file diproses **100% lokal & gratis penuh di PC Anda tanpa lisensi**.

Fitur yang tersedia di versi desktop mandiri:
- **Riset Pasar H-60 & Generator Brief Anti-Similar** (18 niche musiman & evergreen, pembersih kata spam/merek, 3 judul SEO, hingga 40 keyword, 3 konsep prompt beda sudut)
- **Upscale Ubin-Ubin 2D** (2× / 4× dengan halo tepi, aman RAM hingga 64 MP, ekspor PNG/JPG)
- **QC & Detektor Similar Content** (hingga 120 gambar batch, cek 4 MP+, blur, clipping, pengelompokan dHash, rekomendasi 1 `TERBAIK`, ekspor CSV Adobe Stock)
- **Studio Animasi HTML** (sandbox offline terisolasi `/sandbox/preview` + 3 template bawaan)

### Cara A: Pasang Paket `.deb` (Ubuntu / Debian / Mint / Pop!_OS)
Unduh `stockrender_<versi>_all.deb` dari halaman **GitHub Releases**, lalu jalankan:
```bash
sudo dpkg -i stockrender_0.2.5_all.deb
stockrender
```
Setelah terpasang, ikon **StockRender** juga otomatis muncul di menu aplikasi Linux. Untuk menghapus:
```bash
sudo apt remove stockrender
```

### Cara B: Pasang dari File `.tar.gz` / Repositori (Semua Distro Linux)
```bash
tar -xzf StockRender-v0.2.5-linux.tar.gz
cd desktop-linux
chmod +x install.sh uninstall.sh launch.sh
./install.sh
```
Untuk menghapus instalasi:
```bash
./uninstall.sh
```

---

## Solusi Khusus Intel Ivy Bridge (HD 2500/4000) & Vulkan Tidak Lengkap

GPU Intel generasi **Ivy Bridge** di Linux menggunakan driver Mesa `ANV` yang dukungan Vulkan-nya belum lengkap. StockRender menangani ini otomatis:

- **Deteksi otomatis di Desktop Linux:** `server.py` membaca PCI ID DRM (`0x0152`, `0x0156`, `0x015a`, `0x0162`, `0x0166`, `0x016a`) dan `lspci`. Saat Ivy Bridge terdeteksi, jendela Chromium/Chrome otomatis dijalankan memakai **OpenGL aman (Mesa `crocus`)** dan menonaktifkan jalur Vulkan/ANGLE Vulkan/Skia Graphite.
- **Pilihan mode manual (klik kanan ikon menu atau terminal):**
  - `stockrender --compat` — Mode Aman **OpenGL** (Vulkan nonaktif)
  - `stockrender --software` — Mode **Software CPU** penuh (jika layar tetap berkedip/hitam)
  - `STOCKRENDER_RENDER_MODE=gl stockrender` — Set via environment variable
- **APK Android di Waydroid (Ivy Bridge):** Mesin upscale Android otomatis mendeteksi Vulkan parsial/Waydroid (`vulkanLevel <= 0`, Vulkan `< 1.2`, atau fingerprint Waydroid/Ivy Bridge/llvmpipe) dan langsung memakai **CPU Ubin Aman** agar tidak crash atau menghasilkan ubin hitam.

---

## Pilihan 2 — APK Android Native di Linux via Waydroid (Fitur Penuh, Juga Full Free di PC)

Jika Anda membutuhkan fitur penuh versi Android (**render MP4 4K HEVC/H.264 native dengan Media3 & Color Grading**), pasang APK StockRender melalui **Waydroid** — saat dijalankan di **Waydroid / ChromeOS / PC**, semua fitur otomatis terbuka **100% gratis** (lisensi Gumroad hanya berlaku di HP Android):

1. Pasang Waydroid sesuai distro Linux Anda: <https://docs.waydro.id/>
2. Pastikan Waydroid sudah berjalan (`waydroid session start`).
3. Jalankan skrip helper:
   ```bash
   cd desktop-linux
   ./install.sh --waydroid ../StockRender-v0.2.5-debug.apk
   ```
4. APK `StockRender` sudah dirancang siap-desktop (`touchscreen` opsional, jendela dapat diubah ukurannya tanpa restart, dan otomatis memakai navigasi samping `NavigationRail` pada jendela lebar `>= 600dp`).

---

## Catatan Keamanan
- Server lokal `desktop-linux/app/server.py` hanya mengikat alamat `127.0.0.1` (tidak dapat diakses dari jaringan luar) dan mematikan directory listing.
- Pratinjau HTML berjalan di dalam iframe terisolasi `sandbox="allow-scripts"`.

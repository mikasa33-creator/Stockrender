# StockRender License Worker

Backend lisensi Gumroad untuk Cloudflare Workers + D1. Worker ini memverifikasi pembelian ke Gumroad di sisi server, mengelola maksimal dua perangkat aktif per lisensi, lalu menerbitkan entitlement bertanda tangan RSA untuk aplikasi Android.

## Endpoint

- `GET /health` — health check.
- `POST /activate` — verifikasi Gumroad dan daftarkan perangkat.
- `POST /validate` — validasi perangkat aktif dan terbitkan entitlement baru.
- `POST /deactivate` — lepaskan slot perangkat secara eksplisit.

Body POST:

```json
{
  "licenseKey": "GUMROAD-LICENSE-KEY",
  "deviceId": "stable-random-device-id",
  "deviceName": "Android phone"
}
```

## Ketentuan keamanan

- Gumroad dipanggil dari Worker dengan `increment_uses_count=false`; penghitung global Gumroad bukan pembatas perangkat.
- D1 hanya menyimpan SHA-256 dari license key, bukan key mentah.
- Maksimal dua perangkat aktif ditegakkan oleh SQLite triggers dan D1 batch.
- Tidak ada auto-expiry perangkat. Slot hanya dilepas melalui `/deactivate` atau ketika lisensi dicabut setelah verifikasi Gumroad gagal.
- Entitlement ditandatangani RSA PKCS#1 v1.5 + SHA-256 dan berlaku 14 hari. Android memverifikasi signature, produk, hash lisensi, ID perangkat, serta waktu kedaluwarsa.
- Private key hanya disimpan sebagai Worker Secret. Public key di Android bukan rahasia.
- ID perangkat berupa UUID acak stabil per instalasi; bukan hardware attestation. Aplikasi yang dimodifikasi masih dapat mencoba meniru ID.
- CORS bukan autentikasi. Sebelum produksi, aktifkan Cloudflare rate limiting/WAF dan pantau penyalahgunaan endpoint.
- Permintaan ke Gumroad memiliki timeout 10 detik. Kegagalan layanan tidak otomatis menghapus lisensi; validasi online gagal secara tertutup, sementara entitlement lokal tetap berlaku sampai expiry.
- Pembatalan langganan tidak langsung dicabut jika masa berbayar masih berjalan; Worker mencabut saat Gumroad melaporkan ended/failed.

## Prasyarat

- Node.js 22 atau lebih baru.
- Wrangler 4.
- Akun Cloudflare dengan Workers dan D1 aktif.
- D1 database bernama `stockrender-licenses` dengan ID yang sudah tercantum di `wrangler.toml`.
- Gumroad product ID yang benar.
- Pasangan RSA yang cocok: private key PKCS#8 di Cloudflare, public key yang tertanam di Android.

## Persiapan satu kali

Jalankan dari root repository:

```sh
npm install
npx wrangler login
npx wrangler whoami
```

Pastikan binding D1 di `wrangler.toml` menunjuk database yang benar. Cek daftar database:

```sh
npx wrangler d1 list
```

### 1. Pasang private key sebagai Worker Secret

Buat/gunakan pasangan RSA yang sama dengan public key yang tertanam di Android. Private key dari Termux yang dibuat dengan `openssl genpkey` berformat PKCS#8:

```sh
npx wrangler secret put LICENSE_SIGNING_PRIVATE_KEY
```

Saat prompt muncul, masukkan seluruh isi `license-private.pem` termasuk baris BEGIN/END. Jangan masukkan private key ke file repository, GitHub variable, APK, atau chat. Jangan buat pasangan key baru setelah APK menggunakan public key ini; keduanya harus cocok.

### 2. Terapkan schema D1

Perintah ini mengubah database remote. Jalankan hanya setelah memastikan nama dan ID database:

```sh
npx wrangler d1 execute stockrender-licenses --remote --file=backend/license-worker/schema.sql
```

Schema menggunakan `IF NOT EXISTS`, jadi aman untuk dijalankan ulang pada instalasi yang sama. Jangan menjalankan terhadap database produksi yang berisi tabel dengan struktur berbeda tanpa audit terlebih dahulu.

### 3. Jalankan pemeriksaan sebelum deploy

```sh
npm run typecheck
npx wrangler deploy --dry-run
python3 backend/license-worker/tests/schema_test.py
```

GitHub Actions juga menjalankan tiga pemeriksaan tersebut pada perubahan Worker.

### 4. Deploy Worker

Setelah secret dan schema siap:

```sh
npx wrangler deploy
```

Wrangler akan menampilkan URL Worker, umumnya `https://stockrender-license.<subdomain>.workers.dev`. Uji:

```sh
curl -i https://<URL-WORKER>/health
```

Harus mengembalikan HTTP 200 dan JSON `{"ok":true,"service":"stockrender-license"}`.

## Konfigurasi Android

- Set GitHub Actions **Variable** `LICENSE_API_URL` ke URL Worker (tanpa slash di akhir).
- Untuk build lokal, set environment variable `LICENSE_API_URL` sebelum menjalankan Gradle.
- `GUMROAD_PRODUCT_ID` tersedia sebagai konfigurasi Worker di `wrangler.toml`; cocokkan dengan product yang sama di Gumroad.
- Public key RSA sudah ditanam di `ProLicenseManager.kt`. Jangan mengganti private key Worker tanpa memperbarui public key aplikasi dan merilis APK baru.
- SharedPreferences lisensi dikecualikan dari cloud backup dan device transfer.
- Pengguna dengan record lisensi lama tanpa entitlement bertanda tangan perlu aktivasi ulang setelah Worker aktif.

## Batasan yang harus dipahami

- Worker/D1 belum diuji end-to-end di akun Cloudflare sampai deployment dan pengujian nyata dilakukan.
- Batas dua perangkat diuji lokal menggunakan SQLite; CI mengulang pengujian ini. Itu bukan pengganti pengujian D1 remote.
- Deaktivasi membutuhkan koneksi. Jika offline, aplikasi mempertahankan record lokal dan meminta pengguna mencoba lagi agar slot server tidak tertinggal.
- Jangan mengaktifkan auto-expiry perangkat tanpa keputusan produk yang eksplisit.

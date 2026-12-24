# StockRender License Worker

Backend lisensi Gumroad untuk Cloudflare Workers + D1.

## Endpoint

- `GET /health`
- `POST /activate` — verifikasi Gumroad dan daftarkan perangkat.
- `POST /validate` — validasi ulang perangkat yang sudah terdaftar.
- `POST /deactivate` — lepaskan slot perangkat secara eksplisit.

Body untuk ketiga endpoint POST:

```json
{
  "licenseKey": "GUMROAD-LICENSE-KEY",
  "deviceId": "stable-random-device-id",
  "deviceName": "Android phone"
}
```

## Keamanan dan batasan

- Worker mengirim `increment_uses_count=false` ke Gumroad; penghitung global Gumroad tidak digunakan sebagai pembatas perangkat.
- Database hanya menyimpan SHA-256 lisensi, bukan lisensi mentah.
- Dua slot aktif ditegakkan oleh SQLite triggers sehingga aktivasi bersamaan tidak dapat melewati batas.
- Slot hanya dilepas oleh endpoint deactivate; tidak ada auto-expiry perangkat.
- Entitlement ditandatangani RSA-SHA256 dan berlaku 14 hari. Android harus memverifikasi tanda tangan dengan public key yang ditanam di aplikasi sebelum fitur Pro diberikan.
- ID perangkat harus berupa identifier acak stabil yang dibuat dan disimpan aplikasi. Ini bukan bukti perangkat keras; aplikasi yang dimodifikasi masih dapat mencoba meniru ID.
- Endpoint publik perlu dilindungi Cloudflare WAF/Rate Limiting rules sebelum produksi. CORS bukan autentikasi.
- Pembatalan langganan tidak langsung dianggap berakhir; akses dicabut saat Gumroad melaporkan subscription ended/failed.

## Setup

1. Pastikan D1 bernama `stockrender-licenses` dengan ID pada `wrangler.toml`.
2. Atur Worker secret `LICENSE_SIGNING_PRIVATE_KEY` menggunakan PEM PKCS#8. Jangan pernah commit private key.
3. Terapkan schema: `npx wrangler d1 execute stockrender-licenses --remote --file=backend/license-worker/schema.sql`.
4. Typecheck: `npm install && npm run typecheck`.
5. Deployment dilakukan terpisah setelah Android client integration dan pengujian end-to-end selesai.

Buat pasangan kunci lokal:

```sh
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out license-private.pem
openssl pkey -in license-private.pem -pubout -out license-public.pem
npx wrangler secret put LICENSE_SIGNING_PRIVATE_KEY
```

Masukkan isi private PEM hanya pada prompt Wrangler lokal. Public key akan dipakai untuk implementasi verifikasi Android.

## Android client configuration

- Set `LICENSE_API_URL` to the deployed Worker base URL (for local builds, export it as an environment variable before Gradle; for GitHub Actions, add it as a repository **Variable** named `LICENSE_API_URL`). Do not include a trailing slash.
- The RSA public key is embedded in `ProLicenseManager.kt`; it is public verification material. Keep the matching private key only in the Worker Secret `LICENSE_SIGNING_PRIVATE_KEY`.
- The client generates a random UUID per installation and persists it in the license preferences, which are excluded from cloud backup and device transfer. The same ID is sent to all three endpoints.
- Legacy local Gumroad-only records have no signed entitlement and are intentionally rejected; affected users must activate again once the Worker is configured.

## Status

Android client kini memakai Worker untuk activate/validate/deactivate, memverifikasi entitlement RSA yang terikat ke lisensi dan ID perangkat, serta menyimpan entitlement bersama lisensi di Android Keystore AES-GCM. `LICENSE_API_URL` harus disetel sebagai GitHub Actions Variable dan environment lokal sebelum build. Client menolak lisensi lama yang belum memiliki entitlement bertanda tangan; pengguna perlu aktivasi ulang setelah backend siap. Integrasi belum diuji end-to-end terhadap D1/Worker dan belum dideploy. Jangan anggap siap produksi sebelum seluruh pengujian selesai.

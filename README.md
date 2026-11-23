# NewYear

Aplikasi Android contoh bertema **Material You** (selalu gelap, warna dinamis dari wallpaper).

## Fitur

- Tema gelap + Dynamic Colors (Android 12+), bisa dimatikan di Setelan
- Tombol (filled, tonal, outlined, text), date picker, time picker, slider, switch, chip, text field
- Toast, dialog, snackbar, dan notifikasi (izin `POST_NOTIFICATIONS` diminta di Android 13+)
- Menu titik tiga: Setelan dan Tentang
- Setelan: warna dinamis, nama panggilan, durasi toast, notifikasi
- Halaman Tentang dengan nama dan versi aplikasi

## Build lewat GitHub Actions

1. Buat repositori GitHub, lalu push seluruh isi folder ini.
2. Buka tab **Actions** → workflow **Build APK** berjalan otomatis (atau jalankan manual lewat *Run workflow*).
3. Unduh APK dari bagian **Artifacts** (`NewYear-debug`). APK debug bisa langsung dipasang.
4. Push tag seperti `v1.0.0` untuk membuat GitHub Release berisi APK.

### APK release bertanda tangan (opsional)

Tambahkan secret di *Settings → Secrets and variables → Actions*:

| Secret | Isi |
| --- | --- |
| `KEYSTORE_BASE64` | hasil `base64 -w0 release.jks` |
| `KEYSTORE_PASSWORD` | password keystore |
| `KEY_ALIAS` | alias key |
| `KEY_PASSWORD` | password key |

Tanpa secret ini, workflow hanya membangun APK debug.

## Build lokal

Butuh JDK 17 dan Android SDK (atau buka di Android Studio).

```bash
gradle wrapper --gradle-version 8.9   # sekali saja, membuat ./gradlew
./gradlew assembleDebug
```

APK ada di `app/build/outputs/apk/debug/`.

## Mengubah versi

Edit `versionCode` dan `versionName` di `app/build.gradle.kts`. Nilainya otomatis tampil di halaman Tentang.

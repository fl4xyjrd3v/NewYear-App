# NewYear

Aplikasi Android penghitung waktu menuju tahun baru, berulang setiap akhir tahun, dengan tema Material You, login Google, video TheFatRat - Xenogenesis, dan animasi pergantian tahun.

## Fitur

- Hitung mundur hari, jam, menit, dan detik memakai waktu internet (SNTP, cadangan HTTP). Layar tetap menyala sepanjang 31 Desember selama aplikasi terbuka.
- Tema gelap dengan Dynamic Colors Android 12+; warna emas menjadi fallback.
- Login melalui Credential Manager Android. Nama, email, dan URL foto profil disimpan di perangkat. ID token Google tidak disimpan atau dikirim ke server.
- Pengingat dua menit sebelum tahun baru, dipasang ulang setelah restart, update aplikasi, atau perubahan jam. Tanpa izin **Alarms & reminders** pada Android 12+, pengingat bisa terlambat. Force stop mematikan alarm sampai aplikasi dibuka lagi, dan sebagian HP perlu izin autostart.
- Perayaan tepat 30 detik: 19 notifikasi parodi bertombol aksi dan balasan (hanya saat aplikasi dibuka), kembang api dan efek lain, senter berkedip 7 detik, dan getaran 8 detik.
- Video YouTube tertanam: disiapkan pukul 23:57:40 dari awal video, diputar otomatis pukul 23:58:59 tanggal 31 Desember, dan berhenti pukul 00:00:30. YouTube atau Android dapat membatasi autoplay pada perangkat tertentu.
- Menu **Tentang** dan **Fitur Developer**. Fitur Developer hanya tampil untuk email pemilik yang dikonfigurasi, memakai waktu perangkat, dan menyediakan demo/reset perayaan.
- Setelah perayaan 30 detik, aplikasi menampilkan dialog dengan tombol **Batalkan** dan **Hapus(X)**. Jika dibiarkan lima detik, Android membuka konfirmasi untuk menghapus NewYear. Penolakan memunculkan pertanyaan **Kamu yakin?**: **Oke** memulai hitung mundur tahun depan, **Hapus** meminta konfirmasi lagi.

Notifikasi selalu berasal dari aplikasi **NewYear**. Nama layanan pada isi notifikasi digunakan sebagai ucapan/parodi; aplikasi tidak mengirim notifikasi yang menyamar sebagai aplikasi lain. Aplikasi tidak meminta izin kamera. Aplikasi tidak meminta izin overlay atau mematikan optimisasi baterai.

## Konfigurasi Google Login dan Fitur Developer

Akun developer tambahan: isi Actions secret `DEVELOPER_EMAILS` dengan satu atau beberapa email, dipisah koma. Berlaku untuk Android dan desktop; email disimpan di hasil build sebagai SHA-256. `dev_owner_email` tetap selalu developer, begitu juga akun tetap yang tercatat (sebagai SHA-256) di `DeveloperAccounts.kt`.

Sebelum login dapat digunakan, edit `app/src/main/res/values/strings.xml`:

- Ganti `google_web_client_id` dengan **Web client ID** dari Google Cloud OAuth.
- Ganti `dev_owner_email` dengan email Google pemilik fitur developer.
- Daftarkan SHA-1 sertifikat aplikasi di OAuth Android Client. Untuk rilis lokal, gunakan sidik jari dari sertifikat yang benar-benar menandatangani APK.

Tanpa Web Client ID yang valid, aplikasi akan menjelaskan konfigurasi yang belum tersedia lalu menutup saat pengguna memilih keluar. Tidak ada kredensial rahasia yang perlu dimasukkan ke APK.

## Build dan GitHub Release

GitHub Actions menjalankan lint, test, dan build pada setiap push. Push ke `main` yang lolos semua job menaikkan versi dan menerbitkan GitHub Release berisi APK debug dan APK release bertanda tangan.

Toolchain: Gradle 8.13, Android Gradle Plugin 8.13.2, Kotlin 2.2.21, JDK 17, dan Android SDK 36.

Build lokal dari Android Studio atau dengan Gradle 8.13 dan Android SDK 36:

```powershell
gradle assembleDebug
```

APK debug dibuat di `app/build/outputs/apk/debug/`.

## Lisensi

Kode proyek ini memakai MIT License. Komponen pihak ketiga tetap tunduk pada lisensinya masing-masing. Video diputar dari YouTube dan tidak disalin atau disertakan di APK.

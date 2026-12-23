# NewYear

Aplikasi Android penghitung waktu menuju tahun baru, berulang setiap akhir tahun, dengan tema Material You, login Google, video TheFatRat - Xenogenesis, dan animasi pergantian tahun.

## Fitur

- Hitung mundur hari, jam, menit, dan detik memakai waktu server saat online.
- Tema gelap dengan Dynamic Colors Android 12+; warna emas menjadi fallback.
- Login melalui Credential Manager Android. Nama, email, dan URL foto profil disimpan di perangkat. ID token Google tidak disimpan atau dikirim ke server.
- Pengingat dua menit sebelum tahun baru. Alarm tepat waktu memakai izin khusus **Alarms & reminders** pada Android 12+; jika dilewati, pengingat hanya muncul saat aplikasi terbuka.
- Perayaan tepat 30 detik: sebelas notifikasi ucapan bertombol aksi, kembang api dan efek lain, senter berkedip 7 detik, dan getaran 8 detik.
- Video YouTube tertanam: disiapkan pukul 23:57:40 mulai detik ke-10, diputar otomatis pukul 23:58:59 tanggal 31 Desember, dan berhenti pukul 00:00:30. YouTube atau Android dapat membatasi autoplay pada perangkat tertentu.
- Menu **Tentang** dan **Fitur Developer**. Fitur Developer hanya tampil untuk email pemilik yang dikonfigurasi, memakai waktu perangkat, dan menyediakan demo/reset perayaan.
- Setelah perayaan 30 detik, aplikasi menampilkan dialog dengan tombol **Batalkan** dan **Hapus(X)**. Jika dibiarkan lima detik, Android membuka konfirmasi untuk menghapus NewYear. Penolakan memunculkan pertanyaan **Kamu yakin?**: **Oke** memulai hitung mundur tahun depan, **Hapus** meminta konfirmasi lagi.

Notifikasi selalu berasal dari aplikasi **NewYear**. Nama layanan pada isi notifikasi digunakan sebagai ucapan/parodi; aplikasi tidak mengirim notifikasi yang menyamar sebagai aplikasi lain. Izin kamera hanya diminta bila tombol lampu kilat dipilih. Aplikasi tidak meminta izin overlay atau mematikan optimisasi baterai.

## Konfigurasi Google Login dan Fitur Developer

Sebelum login dapat digunakan, edit `app/src/main/res/values/strings.xml`:

- Ganti `google_web_client_id` dengan **Web client ID** dari Google Cloud OAuth.
- Ganti `dev_owner_email` dengan email Google pemilik fitur developer.
- Daftarkan SHA-1 sertifikat aplikasi di OAuth Android Client. Untuk rilis lokal, gunakan sidik jari dari sertifikat yang benar-benar menandatangani APK.

Tanpa Web Client ID yang valid, aplikasi akan menjelaskan konfigurasi yang belum tersedia lalu menutup saat pengguna memilih keluar. Tidak ada kredensial rahasia yang perlu dimasukkan ke APK.

## Build dan GitHub Release

GitHub Actions membangun APK debug setiap ada push ke `main` dan saat tag `v*` didorong. Tag `v1.0.1` membuat GitHub Release berisi APK yang dapat dipasang. APK Actions memakai debug signing, sehingga cocok untuk uji coba dan bukan untuk distribusi Play Store.

Toolchain: Gradle 8.13, Android Gradle Plugin 8.13.2, Kotlin 2.2.21, JDK 17, dan Android SDK 36.

Build lokal dari Android Studio atau dengan Gradle 8.13 dan Android SDK 36:

```powershell
gradle assembleDebug
```

APK debug dibuat di `app/build/outputs/apk/debug/`.

## Lisensi

Kode proyek ini memakai MIT License. Komponen pihak ketiga tetap tunduk pada lisensinya masing-masing. Video diputar dari YouTube dan tidak disalin atau disertakan di APK.

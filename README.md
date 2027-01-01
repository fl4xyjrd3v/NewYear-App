# NewYear

Aplikasi Android penghitung waktu menuju tahun baru, berulang setiap akhir tahun, dengan tema Material You, login Google, video TheFatRat - Xenogenesis, dan animasi pergantian tahun.

## Fitur

- Hitung mundur hari, jam, menit, dan detik memakai waktu internet (SNTP, cadangan HTTP). Layar tetap menyala sepanjang 31 Desember selama aplikasi terbuka.
- Tema gelap dengan Dynamic Colors Android 12+; warna emas menjadi fallback.
- Login melalui Credential Manager Android. Nama, email, dan URL foto profil disimpan di perangkat. ID token Google tidak disimpan atau dikirim ke server.
- Pengingat dua menit sebelum tahun baru, dipasang ulang setelah restart, update aplikasi, atau perubahan jam. Tanpa izin **Alarms & reminders** pada Android 12+, pengingat bisa terlambat. Force stop mematikan alarm sampai aplikasi dibuka lagi, dan sebagian HP perlu izin autostart.
- Perayaan tepat 30 detik: 19 notifikasi parodi bertombol aksi dan balasan (hanya saat aplikasi dibuka), kembang api dan efek lain, senter berkedip 7 detik, dan getaran 8 detik.
- Video di Android bisa diganti file dari perangkat lewat menu **Pilih file video**; bila file gagal dibuka, kembali ke YouTube.
- Video YouTube tertanam: disiapkan pukul 23:57:40 dari awal video, diputar otomatis pukul 23:58:59 tanggal 31 Desember, dan berhenti pukul 00:00:30. YouTube atau Android dapat membatasi autoplay pada perangkat tertentu.
- Menu **Tentang** dan **Fitur Developer**. Fitur Developer hanya tampil untuk akun developer, memakai waktu perangkat, dan menyediakan demo/reset perayaan.
- Setelah perayaan 30 detik, aplikasi menampilkan dialog dengan tombol **Batalkan** dan **Hapus(X)**. Jika dibiarkan lima detik, Android membuka konfirmasi untuk menghapus NewYear. Penolakan memunculkan pertanyaan **Kamu yakin?**: **Oke** memulai hitung mundur tahun depan, **Hapus** meminta konfirmasi lagi.

Notifikasi selalu berasal dari aplikasi **NewYear**. Nama layanan pada isi notifikasi digunakan sebagai ucapan/parodi; aplikasi tidak mengirim notifikasi yang menyamar sebagai aplikasi lain. Aplikasi tidak meminta izin kamera. Aplikasi tidak meminta izin overlay atau mematikan optimisasi baterai.

## Konfigurasi Google Login dan Fitur Developer

Akun developer: tambah atau hapus email di `app/src/main/java/com/flaxbytz/newyear/DeveloperAccounts.kt`. Berlaku untuk Android dan desktop.

Sebelum login dapat digunakan, edit `app/src/main/res/values/strings.xml`:

- Ganti `google_web_client_id` dengan **Web client ID** dari Google Cloud OAuth.
- Daftarkan SHA-1 sertifikat aplikasi di OAuth Android Client. Untuk rilis lokal, gunakan sidik jari dari sertifikat yang benar-benar menandatangani APK.

Tanpa Web Client ID yang valid, aplikasi akan menjelaskan konfigurasi yang belum tersedia lalu menutup saat pengguna memilih keluar. Tidak ada kredensial rahasia yang perlu dimasukkan ke APK.

## Build dan GitHub Release

GitHub Actions menjalankan lint, test, dan build pada setiap push. Push ke `main` yang lolos semua job menaikkan versi dan menerbitkan GitHub Release berisi APK debug dan APK release bertanda tangan.

Toolchain: Gradle 8.14.9, Android Gradle Plugin 8.13.2, Kotlin 2.2.21, JDK 17, dan Android SDK 36.

Build lokal dari Android Studio atau dengan Gradle 8.14.9 dan Android SDK 36:

```powershell
gradle assembleDebug
```

APK debug dibuat di `app/build/outputs/apk/debug/`.

## Arch Linux

Unduh `newyear-<versi>-1-x86_64.pkg.tar.zst` dari halaman Releases, lalu:

```bash
sudo pacman -U newyear-*.pkg.tar.zst
newyear
```

Codec video ikut terpasang sebagai dependensi. Turunan Arch seperti Manjaro, EndeavourOS, dan CachyOS memakai paket yang sama. Paketnya dirakit dari `.rpm` build Fedora (`packaging/arch/PKGBUILD`).

## Lisensi

Kode proyek ini memakai MIT License. Komponen pihak ketiga tetap tunduk pada lisensinya masing-masing. Video diputar dari YouTube atau dari file pilihan pengguna, dan tidak disalin atau disertakan di APK.

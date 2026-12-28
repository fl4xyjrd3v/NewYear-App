# NewYear desktop (Windows 10 dan Fedora)

Installer dibuat oleh GitHub Actions, workflow **Build Desktop**. Unduh dari halaman run, bagian *Artifacts*.

- **Video**: taruh di `media/newyear.mp4` lalu push, atau di komputer tujuan pada
  `%APPDATA%\NewYear\newyear.mp4` (Windows) / `~/.config/newyear/newyear.mp4` (Fedora).
- **Login Google**: buat OAuth client jenis *Desktop app* di Google Cloud Console, lalu isi secret
  repositori `GOOGLE_DESKTOP_CLIENT_ID` dan `GOOGLE_DESKTOP_CLIENT_SECRET`. Login wajib, sama
  seperti Android: tanpa keduanya aplikasi hanya menampilkan pesan lalu bisa ditutup, dan build
  installer di GitHub Actions gagal.
- **Codec AV1**: video harus AV1. Bila dekodernya belum ada, Windows diarahkan ke AV1 Video
  Extension di Microsoft Store, dan Fedora memasang `gstreamer1-plugin-dav1d` dari repo resmi.

Logika dan efek perayaan diambil langsung dari sumber Android di `../app`.

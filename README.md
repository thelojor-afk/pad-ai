# Pad AI

Asisten kontrol suara untuk tablet Android, dengan target pengujian awal Redmi Pad SE. Repository ini berisi **kode sumber pengembangan**, bukan APK rilis.

## Prinsip produk

- Pengenalan ucapan menggunakan sherpa-onnx Whisper yang berjalan di perangkat setelah model Indonesia dipasang.
- Audio mikrofon diproses lokal; tidak dikirim ke server.
- Internet hanya diperlukan untuk unduhan model pertama kali yang dimulai secara eksplisit oleh pengguna.
- Tidak memakai root, ADB, atau server cloud untuk kontrol inti.
- Kontrol layar memerlukan izin Accessibility Service Android.
- Perintah yang tidak dikenali tidak menjalankan tindakan.
- Model suara disimpan di penyimpanan privat aplikasi, bukan di dalam APK atau Git.

## Fitur yang sudah terintegrasi di kode sumber

- Dashboard Android berbasis Jetpack Compose.
- Pengenalan ucapan offline menggunakan sherpa-onnx Whisper Tiny Indonesia.
- Pemasang model dengan pemeriksaan ruang penyimpanan, ukuran file, dan SHA-256.
- Penghentian unduhan dan pencegahan unduhan model ganda.
- Parser perintah Bahasa Indonesia dengan penolakan frasa larangan sederhana.
- Buka YouTube, Chrome, dan Pengaturan.
- Kembali, Home, Recent Apps, panel notifikasi, dan Quick Settings.
- Scroll atas/bawah melalui Accessibility Service.
- Membaca teks yang tersedia pada pohon Accessibility.
- Kontrol volume, senyap, dan aktifkan suara kembali.

## Contoh perintah

- "Buka YouTube"
- "Buka Chrome"
- "Buka pengaturan"
- "Kembali"
- "Ke layar utama"
- "Tampilkan aplikasi terakhir"
- "Buka notifikasi"
- "Buka pengaturan cepat"
- "Gulir ke bawah" / "Gulir ke atas"
- "Bacakan layar"
- "Besarkan volume" / "Kecilkan volume"
- "Senyapkan" / "Bunyikan"

## Persiapan penggunaan

1. Pasang aplikasi pada perangkat Android yang didukung.
2. Berikan izin mikrofon.
3. Aktifkan Pad AI di Pengaturan Aksesibilitas Android untuk navigasi, scroll, dan pembacaan teks layar.
4. Pada tab Pengaturan, tekan tombol unduh model suara Indonesia. Unduhan sekitar 146 MiB memerlukan internet dan ruang kosong tambahan.
5. Setelah pemasangan model diverifikasi, pengenalan ucapan berlangsung lokal. Uji kembali dengan Wi-Fi dan data seluler dimatikan.

## Batasan yang belum tervalidasi

- Kelulusan CI memvalidasi kompilasi kode sumber, unit test, dan keberadaan library native ARM64 di dependency; ini bukan bukti bahwa semua fungsi telah berjalan di Redmi Pad SE.
- Akurasi, waktu respons, dan penggunaan RAM model perlu diukur langsung pada perangkat.
- Pembacaan layar hanya dapat membaca teks dan deskripsi yang diekspos aplikasi melalui Accessibility. Konten gambar, video, canvas, dan sebagian aplikasi yang membatasi akses tidak dapat dibacakan.
- Suara balasan menggunakan Android TextToSpeech. Ketersediaan suara Bahasa Indonesia secara offline bergantung pada paket suara yang terpasang di perangkat.
- Beberapa aplikasi mungkin membatasi peluncuran atau kontrol dari layanan Accessibility.

## Pengembangan dan pemeriksaan

Workflow **Android source checks** menjalankan unit test, kompilasi yang diperlukan, dan pemeriksaan library sherpa-onnx ARM64. Workflow tersebut tidak menerbitkan APK dan tidak mengubah runner Termux pribadi.

Pengujian nyata pada Redmi Pad SE masih menjadi gerbang sebelum aplikasi dinyatakan siap. Jangan menganggap aplikasi sudah tervalidasi sepenuhnya hanya karena CI lulus.

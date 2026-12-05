# Pad AI

Asisten kontrol suara untuk tablet Android (target awal: Redmi Pad SE). Repository ini berisi **kode sumber pengembangan**, bukan APK rilis.

## Prinsip produk
- Pengenalan suara dan kontrol utama berjalan lokal setelah model terpasang. Izin INTERNET hanya dipakai oleh tombol unduh model yang dipilih pengguna; tidak ada audio yang dikirim ke server.
- Tidak memakai root, ADB, atau server cloud.
- Kontrol layar hanya berjalan setelah pengguna mengaktifkan Accessibility Service Android.
- Perintah yang tidak dikenali tidak menjalankan tindakan.
- Tidak melakukan klik otomatis pada pembayaran, pengiriman pesan, penghapusan, atau tindakan sensitif.
- Model suara berukuran besar akan dipasang/import terpisah, bukan disimpan di Git.

## Fungsi yang sudah ada di fondasi
- Dashboard Compose dengan status mikrofon dan Accessibility.
- Pengenalan suara on-device Android (jika layanan lokal dan bahasa Indonesia tersedia).
- Parser perintah Bahasa Indonesia dengan pencocokan yang lebih ketat.
- Buka YouTube, Chrome, dan Pengaturan.
- Kembali, Home, Recent Apps, notifikasi, Quick Settings, scroll.
- Naik/turun volume, senyap, dan aktifkan suara kembali.
- Tombol untuk menghentikan sesi mikrofon.

## Perintah suara
- "Buka YouTube"
- "Buka Chrome"
- "Buka pengaturan"
- "Kembali"
- "Ke layar utama"
- "Tampilkan aplikasi terakhir"
- "Buka notifikasi"
- "Buka pengaturan cepat"
- "Gulir ke bawah" / "Gulir ke atas"
- "Besarkan volume" / "Kecilkan volume"
- "Senyapkan" / "Bunyikan"

## Batasan yang diketahui
Mesin pengenal suara mandiri sherpa-onnx sedang diintegrasikan. Unduhan model Indonesia sekitar 146 MiB memerlukan internet dan hanya dimulai saat pengguna menekan tombol unduh. Setelah model terpasang, pengenalan suara dilakukan lokal tanpa koneksi internet. Aplikasi tetap membutuhkan internet untuk mengunduh model dan tidak mengirim audio ke server.

## Tahapan pengembangan berikutnya
1. Integrasi mesin ASR lokal mandiri dengan model multilingual yang mendukung Bahasa Indonesia.
2. Pengelola model lokal (impor/pemeriksaan file, checksum, ukuran dan ruang penyimpanan).
3. Perintah layar berbasis teks dengan konfirmasi untuk aksi yang berisiko.
4. Riwayat perintah lokal, pengaturan sensitivitas, dan respons suara offline.
5. Build/test dan pengujian nyata di Redmi Pad SE sebelum APK dibagikan.

## Pemeriksaan otomatis
Workflow `Android source checks` menjalankan kompilasi dan unit test pada GitHub-hosted runner (penyesuaian setup SDK masih diverifikasi). Workflow ini hanya menguji kode sumber; tidak menerbitkan APK dan tidak menyentuh runner Termux pribadi.\n\n## Build\nProyek memakai Android Gradle Plugin, Kotlin, dan Jetpack Compose. GitHub Actions pada commit `fbc4b90` berhasil menjalankan kompilasi dan unit test. Perubahan setelahnya tetap harus diuji ulang. Kelulusan CI belum membuktikan kompatibilitas ABI arm64-v8a atau keberhasilan pengenalan suara di Redmi Pad SE.

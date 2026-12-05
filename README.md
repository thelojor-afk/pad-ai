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
- Kontrol volume, senyap, aktifkan suara kembali, dan atur volume media dalam persentase.
- Kalkulator suara offline untuk penjumlahan, pengurangan, perkalian, dan pembagian.
- Konversi satuan offline untuk panjang, massa, volume, waktu, ukuran data, dan suhu.
- Catatan suara offline yang disimpan lokal pada perangkat (maksimal 100 catatan, tanpa sinkronisasi cloud).
- Timer suara yang membuka aplikasi Jam Android untuk konfirmasi (detik, menit, jam; maksimal 7 hari).
- Alarm suara offline yang menyiapkan jam dan menit pada aplikasi Jam Android untuk dikonfirmasi pengguna.
- Kamus offline Indonesia–Inggris/Inggris–Indonesia dengan kosakata dan frasa umum dari aktivitas sehari-hari, waktu, makanan, alam, anggota tubuh, pekerjaan, dan teknologi; pencarian kata yang belum tersedia memberi tahu pengguna tanpa mengakses internet.
- Pengetahuan offline untuk pertanyaan pelajaran dasar seperti gravitasi, fotosintesis, tata surya, tubuh manusia, sains, matematika, komputer, geografi, sejarah Indonesia, Pancasila, keamanan digital, dan lingkungan.

## Contoh perintah

- "Buka YouTube"
- "Buka Chrome"
- "Buka Spotify" (atau nama aplikasi lain yang terpasang)
- "Daftar aplikasi"
- "Atur volume 50 persen"
- "Hitung 12 tambah 5"
- "Hitung 20 persen dari 150"
- "Berapa persen 20 dari 80"
- "Konversi 5 km ke meter"
- "Catat belanja besok pagi"
- "Baca catatan"
- "Atur timer 5 menit"
- "Atur alarm jam 6 pagi"
- "Alarm pukul 18:30"
- "Apa arti rumah"
- "Bahasa Inggris selamat pagi"
- "Translate thank you"
- "Bahasa Indonesia beautiful"
- "Apa itu fotosintesis"
- "Jelaskan gravitasi"
- "Mengapa langit biru"
- "Apa itu siklus air"
- "Jelaskan phishing"
- "Apa itu luas lingkaran"
- "Ubah 100 cm menjadi meter"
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

## Percakapan AI online (fitur pengembangan)

- Tombol **BUKA PERCAKAPAN AI ONLINE** membuka ruang chat terpisah.
- Penyedia awal: Groq API melalui endpoint OpenAI-compatible.
- Model awal: `openai/gpt-oss-20b`.
- API key dimasukkan langsung di aplikasi dan dienkripsi memakai Android Keystore.
- Hanya teks percakapan yang dikirim ke penyedia AI. Audio mikrofon untuk Whisper offline tidak dikirim.
- Riwayat konteks dibatasi pada 20 pesan terakhir; percakapan belum disimpan permanen.
- Input suara tersedia melalui tombol BICARA; pengenalan Whisper tetap dilakukan lokal, teks dapat diperiksa sebelum dikirim.
- Balasan dapat dibacakan dengan Android Text-to-Speech jika suara Bahasa Indonesia tersedia.
- Pengaturan API key belum diisi otomatis. Pengguna harus membuat key sendiri di https://console.groq.com/keys.
- Gunakan akun Free saja. Jangan menambahkan metode pembayaran atau meningkatkan ke paket berbayar. Jika kuota gratis habis, aplikasi menampilkan pesan batas kuota dan tidak melakukan upgrade otomatis.
- Jangan mengirim kata sandi, API key lain, atau data pribadi sensitif melalui chat online.

## Kemampuan offline

Setelah model Whisper Indonesia diunduh satu kali, pengenalan suara berjalan di perangkat tanpa internet. Perintah offline yang tersedia saat ini meliputi:

- Navigasi: kembali, beranda, aplikasi terbaru, notifikasi, pengaturan cepat, gulir atas/bawah.
- Membaca teks yang terlihat di layar melalui Accessibility Service dan Android Text-to-Speech.
- Timer: ucapkan "Atur timer 5 menit"; Pad AI membuka aplikasi Jam dan pengguna mengonfirmasi timer.
- Alarm: ucapkan "Atur alarm jam 6 pagi" atau "Alarm pukul 18:30"; Pad AI menyiapkan alarm di aplikasi Jam dan pengguna mengonfirmasi. Format 12 jam dengan pagi/siang/sore/malam dan format 24 jam didukung.
- Catatan lokal: simpan dengan perintah "Catat ..." dan tampilkan dengan "Baca catatan"; catatan disimpan privat di perangkat.
- Kalkulator suara offline: penjumlahan, pengurangan, perkalian, pembagian, dan persentase (misalnya "Hitung 12 tambah 5").
- Konversi satuan offline: panjang (mm, cm, m, km, inci, kaki), massa (mg, g, kg, ton), volume (ml, liter), waktu (detik, menit, jam, hari), data (byte, KB, MB, GB), dan suhu (Celsius, Fahrenheit, Kelvin).
- Volume media: naik, turun, senyap, bunyikan, dan atur persentase dengan perintah "Atur volume 50 persen" (rentang 0–100).
- Membuka aplikasi: YouTube, browser, kamera, galeri, kalkulator, Google Maps, WhatsApp, pengelola file, dan jam/alarm (bergantung aplikasi yang terpasang).
- Pengaturan perangkat: Wi-Fi, Bluetooth, tampilan, dan suara.
- Informasi lokal: status baterai, waktu, tanggal, bantuan perintah, dan daftar aplikasi terpasang.
- Membuka aplikasi yang terpasang dengan perintah "Buka [nama aplikasi]"; jika nama cocok dengan beberapa aplikasi, Pad AI meminta nama yang lebih spesifik.

Perintah dijalankan secara lokal. Ketersediaan aplikasi tujuan dan dukungan tiap halaman Android bergantung perangkat. Aksesibilitas harus diaktifkan secara manual. Membaca layar hanya bekerja pada teks yang diekspos aplikasi ke Accessibility Service; konten gambar/video/canvas tidak dijamin terbaca.

## Persiapan AI online

1. Buat API key pada dashboard Groq: https://console.groq.com/keys.
2. Pastikan akun tetap pada Free tier dan jangan menambahkan metode pembayaran.
3. Buka Pad AI → **BUKA PERCAKAPAN AI ONLINE**.
4. Tempel API key ke kolom yang tersedia lalu simpan.
5. Mulai percakapan. Koneksi internet diperlukan untuk jawaban AI online.

Groq menerapkan batas penggunaan per model dan dapat mengembalikan HTTP 429 ketika kuota/rate limit tercapai. Batas akun dapat berubah; periksa halaman Limits di dashboard. Dokumentasi: https://console.groq.com/docs/rate-limits.

## Batasan yang belum tervalidasi

- Kelulusan CI memvalidasi kompilasi kode sumber, unit test, dan keberadaan library native ARM64 di dependency; ini bukan bukti bahwa semua fungsi telah berjalan di Redmi Pad SE.
- Akurasi, waktu respons, dan penggunaan RAM model perlu diukur langsung pada perangkat.
- Pembacaan layar hanya dapat membaca teks dan deskripsi yang diekspos aplikasi melalui Accessibility. Konten gambar, video, canvas, dan sebagian aplikasi yang membatasi akses tidak dapat dibacakan.
- Suara balasan menggunakan Android TextToSpeech. Ketersediaan suara Bahasa Indonesia secara offline bergantung pada paket suara yang terpasang di perangkat.
- Beberapa aplikasi mungkin membatasi peluncuran atau kontrol dari layanan Accessibility.

## Pengembangan dan pemeriksaan

Workflow **Android source checks** menjalankan unit test, kompilasi yang diperlukan, dan pemeriksaan library sherpa-onnx ARM64. Workflow tersebut tidak menerbitkan APK dan tidak mengubah runner Termux pribadi.

Pengujian nyata pada Redmi Pad SE masih menjadi gerbang sebelum aplikasi dinyatakan siap. Jangan menganggap aplikasi sudah tervalidasi sepenuhnya hanya karena CI lulus.

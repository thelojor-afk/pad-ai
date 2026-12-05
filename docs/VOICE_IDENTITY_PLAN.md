# Pad AI — Percakapan dan Pengenalan Suara Pemilik

Status: rancangan implementasi, belum menjadi fitur APK.

## Urutan pengembangan

1. Stabilkan percakapan terlebih dahulu: riwayat konteks sesi, tombol bicara, transkripsi lokal, status mendengarkan/berpikir/berbicara, dan pemulihan jika jaringan atau kuota AI gagal.
2. Tambahkan profil suara pemilik secara opsional dan sepenuhnya lokal.
3. Setelah percakapan stabil, hubungkan profil tersebut ke kebijakan kendali tablet. Pengenalan suara tidak boleh langsung memberi hak istimewa untuk menjalankan tindakan sensitif.

## Pendaftaran suara (enrollment)

- Pengguna membuka Pengaturan > Profil Suara dan menekan Mulai pendaftaran.
- Aplikasi menjelaskan tujuan, pemrosesan lokal, keterbatasan, dan cara menghapus profil.
- Rekam beberapa frasa pendek yang ditampilkan aplikasi, dalam beberapa pengulangan. Jangan mendaftarkan dari satu sampel saja.
- Tolak sampel yang terlalu singkat, terlalu bising, terpotong, atau tidak memiliki tingkat keyakinan memadai.
- Simpan representasi/embedding suara dan metadata minimum di penyimpanan privat aplikasi; jangan simpan rekaman mentah setelah ekstraksi kecuali pengguna memilih diagnostik secara eksplisit.
- Sediakan Uji profil, Daftarkan ulang, dan Hapus profil.

## Verifikasi pembicara

- Jalankan pencocokan speaker secara lokal, terpisah dari Whisper ASR. Whisper mengubah ucapan menjadi teks; ia bukan autentikasi identitas pembicara.
- Gunakan model speaker-embedding yang kompatibel dengan Android ARM64 dan lisensinya telah diperiksa. Jangan menganggap sherpa-onnx Whisper yang sudah ada otomatis menyediakan speaker verification.
- Terapkan ambang skor yang diuji pada perangkat, dengan hasil tiga keadaan: cocok, tidak cocok, dan tidak yakin.
- Jika tidak yakin, minta pengguna mengulang; jangan menebak.
- Jangan mengklaim anti-penipuan atau liveness kecuali ada mekanisme dan pengujian khusus. Rekaman suara dapat meniru pemilik.

## Privasi dan keselamatan

- Audio dan embedding tetap di perangkat; tidak dikirim ke Groq atau layanan cloud.
- Profil suara hanya untuk personalisasi/menandai kemungkinan pembicara, bukan satu-satunya faktor autentikasi atau pengganti PIN/biometrik Android.
- Jangan gunakan hasil cocok untuk membuka kunci, menyetujui pembayaran, menghapus data, mengirim pesan, atau tindakan sensitif lainnya.
- Pengguna dapat menggunakan chat tanpa profil suara dan dapat menghapus profil kapan saja.
- Jangan mengaktifkan mikrofon terus-menerus di latar belakang. Perekaman hanya saat pengguna menekan tombol atau mengaktifkan sesi yang jelas terlihat.

## Gerbang pengujian sebelum APK

- Unit test ekstraksi fitur, normalisasi embedding, ambang, dan status tidak yakin.
- Uji pembicara pemilik vs pembicara lain, kondisi bising, jarak mikrofon, perubahan volume, dan variasi sesi/hari.
- Ukur ukuran model, waktu pemrosesan, RAM, panas, dan konsumsi baterai pada Redmi Pad SE.
- Pastikan mode pesawat tetap dapat melakukan pendaftaran/verifikasi setelah model tersedia.
- Pastikan tidak ada audio mentah, embedding, atau transkrip pribadi yang masuk log CI.
- Build debug baru hanya setelah kompilasi, unit test, pemeriksaan dependensi/lisensi, dan pemeriksaan ARM64 lulus.

## Batasan yang harus dijelaskan di UI

Pengenalan suara bersifat probabilistik dan dapat salah. Suara berubah karena sakit, lelah, jarak, mikrofon, dan kebisingan. Ini fitur kenyamanan/personalization, bukan sistem keamanan biometrik yang dijamin.

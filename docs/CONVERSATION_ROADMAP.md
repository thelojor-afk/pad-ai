# Pad AI — Roadmap Peningkatan Percakapan

Status: spesifikasi pengembangan; belum mengubah perilaku APK.

## Sasaran produk

Prioritas pertama adalah membuat Pad AI nyaman diajak bercakap-cakap dalam Bahasa Indonesia. Pengenalan identitas suara pemilik menjadi tahap sesudah fondasi percakapan stabil. Kendali tablet bukan fokus tahap ini.

## Tahap A — kualitas percakapan online

1. **Konteks sesi yang konsisten**
   - Simpan giliran user dan assistant dalam satu sesi.
   - Batasi jumlah pesan dan ukuran karakter agar permintaan tidak membengkak.
   - Tombol Percakapan Baru membersihkan konteks sesi secara jelas.
   - Jangan menyimpan riwayat permanen tanpa pilihan pengguna.

2. **Ketahanan jaringan dan kuota**
   - Bedakan timeout, offline, API key tidak valid, rate limit, dan kuota habis.
   - Tampilkan pesan Bahasa Indonesia yang menjelaskan penyebab dan langkah berikutnya.
   - Jangan mengulang request tanpa batas.
   - Jangan berpindah ke provider berbayar atau mengaktifkan billing otomatis.
   - Pertahankan teks pesan yang gagal agar pengguna dapat mencoba lagi.

3. **Pengalaman chat**
   - Cegah pengiriman ganda saat request masih berjalan.
   - Tampilkan status mengirim/menunggu/gagal.
   - Sediakan batal untuk request yang sedang menunggu jika implementasi mendukung.
   - Pertahankan draf ketika pengguna berpindah layar atau request gagal.
   - Tampilkan jawaban panjang dengan format yang mudah dibaca.

4. **Suara**
   - Pertahankan alur tekan Bicara → transkripsi Whisper lokal → pengguna meninjau teks → Kirim.
   - TTS hanya membaca jawaban setelah tersedia dan dapat dihentikan.
   - Jangan merekam terus-menerus di latar belakang.
   - Jelaskan bahwa audio untuk transkripsi tetap lokal; hanya teks yang dikirim ke Groq saat pengguna menekan Kirim.

## Tahap B — personalisasi dan memori lokal

- Pengguna dapat memilih nama panggilan dan gaya jawaban.
- Memori eksplisit disimpan lokal, dapat dilihat, diedit, dan dihapus.
- Jangan menyimpulkan atau menyimpan data sensitif secara otomatis.
- Sesi chat dan memori personal harus dipisahkan agar pengguna dapat menghapus salah satunya.

## Tahap C — profil suara pemilik

- Gunakan model speaker embedding terpisah dari Whisper ASR.
- Pendaftaran memakai beberapa frasa dalam beberapa sesi.
- Simpan embedding minimum secara privat di perangkat; hapus audio mentah setelah ekstraksi.
- Hasil verifikasi: cocok / tidak cocok / tidak yakin. Pada kondisi tidak yakin, minta ulang.
- Fitur opsional dan dapat dihapus; bukan pengganti PIN/biometrik dan bukan anti-spoofing terjamin.
- Tidak memberi otorisasi untuk tindakan sensitif.

## Matriks uji penerimaan

### Percakapan
- Pertanyaan tunggal dan pertanyaan lanjutan yang merujuk jawaban sebelumnya.
- Ganti topik lalu kembali ke topik awal.
- Percakapan baru tidak membawa konteks sesi sebelumnya.
- Jawaban kosong atau format API tak terduga ditangani dengan aman.

### Jaringan dan kuota
- Mode pesawat sebelum kirim.
- Wi-Fi terputus ketika request berlangsung.
- Timeout server.
- API key salah.
- HTTP 429/rate limit dan kuota habis.
- Tombol kirim cepat berulang tidak membuat duplikat.

### Audio dan privasi
- Izin mikrofon ditolak lalu diberikan kemudian.
- Whisper gagal atau model belum diunduh.
- Pengguna mengedit hasil transkripsi sebelum mengirim.
- Pastikan audio, API key, dan teks privat tidak ditulis ke log CI.
- Verifikasi hanya teks yang disetujui pengguna yang dikirim ke provider AI.

## Kriteria sebelum APK debug baru

- Android compile dan seluruh unit test lulus.
- Pemeriksaan native ARM64 lulus.
- Uji alur UI percakapan dan error state.
- Periksa ukuran APK serta izin aplikasi.
- Build hanya debug artifact; tidak membuat release atau deployment.
- Uji akhir di Redmi Pad SE, karena CI tidak membuktikan mikrofon, TTS, performa, dan perilaku jaringan pada perangkat nyata.

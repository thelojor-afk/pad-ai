# Pad AI

Asisten Android offline untuk Redmi Pad SE. Ini adalah sumber pengembangan, belum APK rilis.

## Prinsip
- Audio diproses lokal, tanpa mengirim rekaman ke cloud.
- Kontrol melalui Android Accessibility Service yang diaktifkan sendiri oleh pengguna.
- Tidak memerlukan root.
- Tindakan sensitif wajib meminta konfirmasi.
- Model suara lokal akan dikelola terpisah dan tidak dimasukkan ke Git.

## Roadmap
1. Fondasi Android, dashboard, parser bahasa Indonesia, pengenalan suara on-device.
2. Mesin STT offline mandiri Sherpa-ONNX untuk konsistensi lintas perangkat.
3. Kontrol layar, navigasi, scroll, dan interaksi berbasis teks.
4. Pengujian di Redmi Pad SE dan penyempurnaan UI.

Catatan: Android on-device speech hanya bekerja jika layanan dan model bahasa offline tersedia di perangkat. Aplikasi tidak memakai fallback jaringan.

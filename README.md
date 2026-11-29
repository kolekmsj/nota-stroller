# Nota Stroller

Aplikasi Android lokal untuk membuat, mengelola, mencetak, dan menyimpan nota pembayaran persewaan stroller. Nama aplikasi dan icon diperbarui menjadi Nota Stroller.

## Print Thermal dan PDF
- Pada pratinjau nota tersedia **Print Nota** dan **Simpan PDF**.
- Android membuka dialog sistem Print. Pilih printer thermal yang sudah terhubung (Bluetooth/Wi-Fi/USB melalui layanan printer Android) untuk cetak.
- Untuk PDF, pilih **Save as PDF / Simpan sebagai PDF** di dialog Print lalu tentukan folder penyimpanan.
- Menu Setting menyediakan pilihan kertas thermal **58 mm** atau **80 mm**.

## Build lewat GitHub Actions (HP Android)
1. Upload isi proyek ke repository GitHub.
2. Commit ke `main` atau jalankan workflow manual di tab Actions.
3. Buka workflow **Build Nota Stroller APK**, unduh artifact **Nota-Stroller-APK**, lalu instal APK di Android.

Catatan: dukungan printer bergantung pada printer dan aplikasi/layanan print yang terpasang di Android.

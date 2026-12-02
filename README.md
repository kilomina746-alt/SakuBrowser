# Saku Browser

Browser Android sederhana berbasis Android WebView.

## Fitur
- Kolom alamat dan pencarian Google
- Navigasi kembali, maju, beranda, dan muat ulang
- Download melalui Android DownloadManager dengan notifikasi sistem
- Daftar status unduhan dan pintasan folder Download
- Simpan hostname DNS dan buka pengaturan Private DNS Android
- Ikon aplikasi menggunakan gambar kompas yang disediakan

## DNS
Android membatasi aplikasi biasa agar tidak dapat mengubah DNS sistem tanpa izin pengguna. Menu DNS menyimpan hostname lalu membuka pengaturan Private DNS Android. Masukkan hostname secara manual di sana, misalnya `dns.google` atau `one.one.one.one`.

## Download
Download dikelola Android DownloadManager. Build awal ini belum menyediakan multi-connection, penjadwalan, atau kontrol pause/resume khusus seperti IDM.

## Build APK
GitHub Actions membangun APK debug setiap kali ada push ke `main`, atau secara manual melalui tab Actions. APK tersedia sebagai artifact bernama `SakuBrowser-debug-apk`.

Untuk build lokal, buka proyek di Android Studio dengan JDK 17 dan jalankan `gradle :app:assembleDebug`.

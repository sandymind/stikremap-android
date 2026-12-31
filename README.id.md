<div align="center">

<img src="app/src/main/res/drawable-nodpi/ikon.png" width="88" alt="">

# StikRemap untuk Android

**Tombol stik rusak? Pindahkan ke tombol lain.**<br>
Aplikasi Android gratis untuk memperbaiki dan menguji stik game. Tanpa root.

<a href="https://github.com/sandymind/stikremap-android/releases/latest/download/StikRemap.apk"><img src="https://img.shields.io/badge/Unduh-APK-3B82F6?style=for-the-badge" alt="Unduh APK" height="40"></a>

Android 10+ (64-bit) · English dan Indonesia

[Read in English](README.md) · [StikRemap untuk Windows](https://github.com/sandymind/stikremap)

<img src="docs/fix.png" width="270" alt="Fix buttons"> <img src="docs/test.png" width="270" alt="Test the result">

</div>

## Yang bisa dilakukan

- **Perbaiki tombol.** Misalnya LB mati, lalu tombol belakang yang mengirim L3 dijadikan LB. Kombinasi tombol juga bisa. Tetap jalan di latar belakang saat Anda bermain.
- **Uji hasil akhir.** Semua tombol, kedua analog, kebundaran, getaran, dan cek drift lengkap dengan saran.
- **Memperbarui diri.** Saat ada versi baru, tekan **Update sekarang** lalu setujui.

Pada kebanyakan stik, game tetap melihat satu stik saja.

## Persiapan

Uji stik langsung bisa dipakai. Perbaikan tombol butuh persiapan sekali, karena Android tidak mengizinkan aplikasi mengubah tombol untuk game lain.

1. Pasang APK-nya. Android mungkin meminta izin memasang aplikasi dari browser.
2. Nyalakan Opsi pengembang: buka **Tentang ponsel**, lalu ketuk **Nomor build** 7 kali.
3. Di StikRemap tekan **Mulai persiapan**, buka **Wireless debugging**, lalu nyalakan. HP harus tersambung ke Wi-Fi.
4. Ketuk **Pair device with pairing code**, lalu ketik kode 6 angkanya di notifikasi StikRemap.
5. Kembali ke StikRemap, tekan **Rekam**, tekan tombol yang masih sehat, pilih tombol yang diterima game, lalu tekan **Aktifkan**.

Setelah itu cukup tekan **Aktifkan**. Persiapan ini butuh Android 11 ke atas. Di Android 10, atau kalau Anda lebih suka, StikRemap bisa memakai [Shizuku](https://shizuku.rikka.app/).

## Yang perlu diketahui

- Android mungkin menampilkan **Can't verify app developer** saat memasang atau memperbarui. Lihat [artinya](#cant-verify-app-developer).
- Baru diuji di satu HP (Infinix GT 20 Pro, Android 16) dengan GameSir T4 Pro lewat Bluetooth. Laporan dari perangkat lain sangat membantu.
- Menekan Aktifkan setelah HP dinyalakan ulang belum diuji. Kalau gagal, nyalakan Wireless debugging lalu coba lagi.
- Stik PlayStation mungkin tercantum dua kali, dengan stik aslinya diam.
- Kalau USB debugging mati, pemindahan mungkin berhenti saat Wi-Fi terputus.
- Sebagian game online mungkin melarang tombol yang dipindahkan. Periksa aturan game Anda.
- Aplikasi memakai jaringan hanya untuk menghubungi Wireless debugging di HP itu sendiri dan mengecek update di GitHub.

## "Can't verify app developer"

Google sekarang memeriksa apakah sebuah aplikasi berasal dari developer yang sudah mendaftarkan identitasnya. StikRemap **belum terdaftar**, jadi Android mungkin menampilkan pesan ini. Isinya soal pendaftaran developer, bukan hasil pemindaian virus.

Menurut Google, aturan ini mulai berlaku 30 September 2026 untuk beberapa toko aplikasi di Brasil, Indonesia, Singapura, dan Thailand, dan [belum berlaku untuk aplikasi yang diunduh langsung](https://developer.android.com/developer-verification/guides/faq). Meski begitu, kami pernah melihat pesannya di satu HP di Indonesia, dan update-nya berhasil pada percobaan berikutnya.

**Pertama, pastikan filenya asli.** Unduh hanya dari repo ini. Setiap [rilis](https://github.com/sandymind/stikremap-android/releases) mencantumkan SHA-256 APK-nya. Update dari dalam aplikasi memeriksanya otomatis.

Kalau Android memblokir pemasangan, pilihannya:

1. **Tidak memasangnya.** Kalau Anda ragu dengan peringatannya, tidak apa-apa berhenti di sini.
2. **Mengizinkannya di pengaturan Android.** Buka **Setelan > Sistem > Opsi pengembang**, nyalakan **Allow apps from unverified developers** (izinkan aplikasi dari developer yang belum terverifikasi), lalu ikuti petunjuknya. Ada masa tunggu 24 jam sekali saja, setelah itu Anda memilih 7 hari atau seterusnya. Android tetap memberi peringatan setiap kali, dan Anda menyetujuinya lewat **Install anyway**. Pengaturan ini berlaku untuk semua aplikasi, bukan hanya StikRemap, jadi baca dulu [panduan Google](https://support.google.com/android/answer/17588095). Kalau nanti dimatikan, update bisa gagal.
3. **Memasang dari komputer lewat ADB**, yang dikecualikan Google dari pemeriksaan ini: `adb install -r StikRemap.apk`

Jangan pernah mengubah pengaturan ini karena disuruh seseorang lewat telepon atau chat.

Cara membangun sendiri ada di [README berbahasa Inggris](README.md#building-it-yourself).

---

Dibuat oleh **Sandy Mind** · [sandymind.my.id](http://sandymind.my.id/) · Dukung lewat [Saweria](https://saweria.co/sandymind)

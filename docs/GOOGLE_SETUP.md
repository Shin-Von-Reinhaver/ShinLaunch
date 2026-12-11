# Menyalakan login Google dan sinkronisasi

Kodenya sudah ada di ShinLaunch (Credential Manager untuk login, Google Drive folder data aplikasi untuk sinkronisasi).
Yang belum ada hanyalah **Client ID** dari proyek Google Cloud milik Anda. Tanpa itu, tombol login menjelaskan bahwa fitur belum dikonfigurasi
dan semua fitur lain (termasuk profil kustom) tetap berfungsi.

Tidak ada backend milik ShinLaunch: data sinkronisasi disimpan di Google Drive **Anda** (folder `appDataFolder`, tersembunyi dari daftar file Drive),
dan token Google tidak disimpan di aplikasi.

## Langkah (sekali saja)

1. Buka https://console.cloud.google.com, buat proyek baru (mis. "ShinLaunch").
2. **APIs & Services > Library**: aktifkan **Google Drive API**.
3. **APIs & Services > OAuth consent screen**: pilih External, isi nama aplikasi dan email. Tambahkan akun Google Anda sebagai *Test user*
   selama aplikasi berstatus Testing. Pada *Scopes* tambahkan `.../auth/drive.appdata`.
4. **Credentials > Create credentials > OAuth client ID**, buat **dua** client:
   - Tipe **Android**: package name `id.shinlaunch`, SHA-1 `0D:98:57:6C:E0:CD:F9:7A:0C:58:CF:57:30:00:FE:E5:0D:DA:9E:4D`
     (keystore debug tetap di `app/debug.keystore`, sehingga SHA-1 sama di setiap build, termasuk build GitHub Actions).
   - Tipe **Web application**: salin **Client ID**-nya (berakhiran `.apps.googleusercontent.com`). Inilah nilai `GOOGLE_WEB_CLIENT_ID`.
5. Berikan Client ID itu ke build, salah satu cara:
   - GitHub Actions: repo > Settings > Secrets and variables > Actions > tab **Variables** > New repository variable `GOOGLE_WEB_CLIENT_ID`.
   - Lokal: buat `secrets.properties` di root proyek berisi `GOOGLE_WEB_CLIENT_ID=xxxx.apps.googleusercontent.com` (sudah di `.gitignore`).
6. Build ulang dan pasang APK. Buka Panel > ketuk foto profil > **Login dengan Google**.

Client ID bukan rahasia, tetapi **jangan** pernah menaruh *Client Secret* atau API key privat di aplikasi.

## Catatan
- Untuk rilis, buat keystore rilis sendiri (jangan memakai keystore debug) dan daftarkan SHA-1-nya sebagai client Android tambahan.
- Jika login gagal dengan pesan "tidak ada kredensial": periksa package name, SHA-1, dan bahwa akun Anda terdaftar sebagai Test user.
- Sinkronisasi memakai aturan sederhana: bila hanya satu sisi yang berubah sejak sinkronisasi terakhir, sisi itu yang dipakai; bila keduanya berubah,
  atau perangkat baru bertemu data cloud, Anda diminta memilih mana yang dipakai. Tidak ada penimpaan diam-diam.

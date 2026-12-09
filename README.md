# ShinLaunch

Launcher Android independen (Kotlin + Jetpack Compose) dengan identitas visual sendiri: layar Home berhalaman,
dock, folder, app drawer, pencarian global, panel produktivitas (swipe kiri→kanan dari Home pertama), dan kustomisasi mendalam.
ShinLaunch **tidak berafiliasi** dengan Microsoft maupun Nova Launcher; tidak ada logo, nama, ikon, atau aset mereka yang dipakai.

> **Status: v0.1.0, belum pernah dibangun (build) atau dijalankan di perangkat.**
> Kode ditulis di lingkungan tanpa Android SDK/Gradle. Yang sudah benar-benar diuji hanyalah logika murni Kotlin
> (lihat "Pengujian"). Harapkan beberapa error kompilasi kecil pada build pertama.

## Menjalankan
1. Android Studio Koala+ (atau JDK 17 + Android SDK 34), buka folder ini.
2. `./gradlew assembleDebug` lalu pasang APK, atau tekan Run di Android Studio.
3. Tekan tombol Home → pilih **ShinLaunch** → *Selalu*. Atau: Pengaturan Android > Aplikasi > Aplikasi default > Aplikasi Home.

## Arsitektur
```
domain/    Logika murni tanpa Android: LayoutOps (grid/folder/dock), GridMath, PanelCards, TaskOps, SettingsCodec,
           BackupCodec, AgendaMath (zona waktu/DST), SearchLogic, TimeFormat, antarmuka Account/Sync
data/      DataStore (pengaturan), file JSON atomik (layout, tugas, widget)
platform/  AppRepository (LauncherApps), UsageRepository, CalendarRepository, ContactsRepository, WidgetController, LockController
ui/        Compose: HomeScreen (pager + drag-drop), DrawerScreen, SearchScreen, PanelScreen (kartu), SettingsScreens
LauncherViewModel  satu state holder; MainActivity  izin, widget, file picker
```

## Fitur
Sudah ditulis (belum diverifikasi di perangkat): activity HOME+LAUNCHER, beberapa halaman Home, dock, folder bernama,
drag-and-drop (pindah, buat folder, geser halaman di tepi), menu tekan-lama, layout tersimpan (JSON), pengaturan grid/ikon/margin/folder,
app drawer (cari, urut nama/penggunaan, tab, sembunyikan), pencarian global (aplikasi, kontak, pengaturan sistem, URL),
tema (terang/gelap/sistem, warna dinamis Android 12+, aksen, opasitas, sudut, preset, reset), gestur (atas/bawah/kiri/ketuk dua kali),
animasi + Reduce Motion, panel dengan kartu (sapaan, agenda, tugas lokal, waktu layar, sering digunakan, aplikasi pilihan, aktivitas baru, widget)
yang bisa diurut/disembunyikan, backup/restore file dengan validasi + konfirmasi, reset.

## Belum ada / dibatasi (dan alasannya)
| Hal | Alasan |
|---|---|
| Login Google & sinkronisasi | Butuh proyek Google Cloud/Firebase + backend. Hanya ada antarmuka `AuthRepository`/`SyncRepository` dan implementasi lokal; UI jujur menampilkan "mode lokal". |
| Kartu cuaca | Butuh provider/API cuaca + izin lokasi. Sengaja tidak dibuat daripada menampilkan data palsu. |
| Panel notifikasi / mematikan layar lewat gestur | Tidak ada API resmi untuk launcher; satu-satunya jalan adalah API tersembunyi atau Accessibility Service (dilarang spesifikasi). Kunci layar tersedia via Device Admin (force-lock). |
| Badge notifikasi | Butuh Notification Access (NotificationListenerService); belum diimplementasikan. |
| Icon pack | Belum diimplementasikan (bentuk ikon/mask sudah ada). |
| Widget di grid Home | Saat ini hanya di kartu Widget pada panel. |
| Wallpaper dari galeri | Memakai pemilih wallpaper resmi Android (Tekan lama > Ganti wallpaper). |
| "Salin fitur 100%" | Tidak dilakukan untuk kode/aset/desain Nova & Microsoft Launcher (hak cipta/merek); fungsi setara dibangun dengan implementasi dan desain sendiri. |

Izin runtime (Kalender, Kontak) diminta hanya saat pengguna menekan tombol izin di kartu/pencarian terkait, dengan penjelasan
singkat lebih dulu. Usage Access adalah izin khusus sistem (dibuka lewat layar pengaturan Android). Sebagian OEM membatasi launcher/widget pihak ketiga.

## Pengujian
`./gradlew testDebugUnitTest` menjalankan tes di `app/src/test`. Logika murni di `domain/` (kecuali `BackupCodec`, yang butuh runtime kotlinx.serialization)
sudah dijalankan secara terpisah dengan kompiler Kotlin 2.0.20: 35 tes lolos. Belum ada UI test; build Gradle dan aplikasi belum dijalankan.

## Konfigurasi Google (nanti)
1. Buat proyek Firebase/Google Cloud, daftarkan `id.shinlaunch` + SHA-1.
2. Tambahkan `google-services.json` (sudah di `.gitignore`) dan implementasikan `AuthRepository` dengan Credential Manager.
3. Implementasikan `SyncRepository` ke backend pilihan; jangan menyimpan client secret/API key privat di aplikasi.

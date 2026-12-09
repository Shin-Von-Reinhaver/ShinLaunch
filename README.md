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
domain/    Logika murni tanpa Android: LayoutOps (grid/folder/dock/widget berspan), BadgeMath, WidgetSuggest, GridMath, PanelCards, TaskOps, SettingsCodec,
           BackupCodec, AgendaMath (zona waktu/DST), SearchLogic, TimeFormat, antarmuka Account/Sync
data/      DataStore (pengaturan), file JSON atomik (layout, tugas, widget)
platform/  AppRepository (LauncherApps), UsageRepository, CalendarRepository, ContactsRepository, WidgetController, LockController,
           NotificationBadgeService (badge), ShinAccessibilityService (panel notifikasi/kunci layar)
ui/        Compose: HomeScreen (pager + drag-drop), DrawerScreen, SearchScreen, PanelScreen (kartu), SettingsScreens
LauncherViewModel  satu state holder; MainActivity  izin, widget, file picker
```

## Fitur
Sudah ditulis (belum diverifikasi di perangkat): activity HOME+LAUNCHER, beberapa halaman Home, dock, folder bernama,
drag-and-drop (pindah, buat folder, geser halaman di tepi), menu tekan-lama, layout tersimpan (JSON), pengaturan grid/ikon/margin/folder,
app drawer (cari, urut nama/penggunaan, tab, sembunyikan), pencarian global (aplikasi, kontak, pengaturan sistem, URL),
tema (terang/gelap/sistem, warna dinamis Android 12+, aksen, opasitas, sudut, preset, reset), gestur (atas/bawah/kiri/ketuk dua kali),
animasi + Reduce Motion, backup/restore file dengan validasi + konfirmasi, reset.

- **Widget di grid Home**: tekan lama area kosong > Tambah widget. Ukuran awal dihitung dari ukuran minimum widget; tombol ⋮ di pojok widget:
  ketuk = menu (ubah ukuran / hapus), tekan lama lalu geser = pindahkan. Widget juga bisa ditaruh di panel.
- **Cuaca lewat widget**: kartu Cuaca di panel menampung satu widget dari aplikasi cuaca pilihan Anda (widget bernuansa cuaca disarankan di atas daftar).
  ShinLaunch tidak memanggil API cuaca dan tidak meminta lokasi; kustomisasi tampilan dilakukan oleh widget/aplikasi cuaca itu sendiri.
- **Badge notifikasi** (titik atau angka, atau mati): memakai Akses Notifikasi resmi (`NotificationListenerService`). Hanya jumlah per aplikasi yang dihitung;
  judul/isi notifikasi tidak dibaca. Notifikasi berjalan (mis. musik) tidak dihitung; ringkasan grup tidak dihitung ganda.
- **Panel notifikasi, pengaturan cepat, kunci layar lewat gestur**: memakai layanan Aksesibilitas minimal (`performGlobalAction`; tanpa event, tanpa membaca isi layar).
  Kunci layar juga bisa lewat Device Admin (force-lock).
- **Panel** dengan kartu yang bisa diurut/disembunyikan: sapaan, cuaca (widget), agenda, tugas lokal, waktu layar, sering digunakan, aplikasi pilihan, aktivitas baru, widget.
- **Izin dan akses**: satu layar yang menampilkan status semua akses dan tombol untuk mengaktifkannya; pada pemakaian pertama ada dialog penjelasan yang bisa dilewati.

Akses khusus (Akses Notifikasi, Aksesibilitas, Usage Access, Device Admin) hanya bisa diaktifkan pengguna lewat layar pengaturan Android; aplikasi tidak bisa mengaktifkannya sendiri.
Izin runtime (Kalender, Kontak) diminta saat pengguna menekan tombol izin di kartu/pencarian terkait. Catatan: Google Play membatasi pemakaian layanan Aksesibilitas
untuk selain keperluan aksesibilitas; ini relevan hanya jika aplikasi dipublikasikan di sana.

## Belum ada / dibatasi
| Hal | Alasan |
|---|---|
| Login Google & sinkronisasi | Butuh proyek Google Cloud/Firebase + backend. Hanya ada antarmuka `AuthRepository`/`SyncRepository` dan implementasi lokal; UI menampilkan "mode lokal". |
| Icon pack | Belum diimplementasikan (bentuk ikon/mask sudah ada). |
| Widget ikut backup | Tidak: ID widget khusus perangkat. Setelah restore, widget perlu ditambahkan ulang. |
| Wallpaper dari galeri | Memakai pemilih wallpaper resmi Android (Tekan lama > Ganti wallpaper). |
| "Salin fitur 100%" | Tidak dilakukan untuk kode/aset/desain Nova & Microsoft Launcher (hak cipta/merek); fungsi setara dibangun dengan implementasi dan desain sendiri. |

Sebagian OEM membatasi launcher, widget, atau layanan latar belakang pihak ketiga (mis. mematikan Notification Listener); beberapa perangkat perlu
mengecualikan ShinLaunch dari penghemat baterai agar badge tetap akurat.

## Pengujian
`./gradlew testDebugUnitTest` menjalankan tes di `app/src/test`. Logika murni di `domain/` (kecuali `BackupCodec`, yang butuh runtime kotlinx.serialization)
sudah dijalankan secara terpisah dengan kompiler Kotlin 2.0.20: 48 tes lolos (termasuk widget berspan di grid, badge, dan saran widget cuaca). Belum ada UI test; build Gradle dan aplikasi belum dijalankan.

## Konfigurasi Google (nanti)
1. Buat proyek Firebase/Google Cloud, daftarkan `id.shinlaunch` + SHA-1.
2. Tambahkan `google-services.json` (sudah di `.gitignore`) dan implementasikan `AuthRepository` dengan Credential Manager.
3. Implementasikan `SyncRepository` ke backend pilihan; jangan menyimpan client secret/API key privat di aplikasi.

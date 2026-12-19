# ShinLaunch

Launcher Android independen (Kotlin + Jetpack Compose) dengan identitas visual sendiri: layar Home berhalaman,
dock, folder, app drawer, pencarian global, panel produktivitas (swipe kiri→kanan dari Home pertama), dan kustomisasi mendalam.
ShinLaunch **tidak berafiliasi** dengan Microsoft maupun Nova Launcher; tidak ada logo, nama, ikon, atau aset mereka yang dipakai.

> **Status: v0.6.1. Dibangun dan diuji di GitHub Actions (lihat tab Actions dan "Pengujian"); belum pernah dijalankan di perangkat nyata.**
> APK debug hasil build CI tersedia sebagai artifact `shinlaunch-debug` pada setiap run.

## Menjalankan
1. Android Studio Koala+ (atau JDK 17 + Android SDK 34), buka folder ini.
2. `./gradlew assembleDebug` lalu pasang APK, atau tekan Run di Android Studio.
3. Tekan tombol Home → pilih **ShinLaunch** → *Selalu*. Atau: Pengaturan Android > Aplikasi > Aplikasi default > Aplikasi Home.

## Arsitektur
```text
domain/    Logika murni tanpa Android: LayoutOps (grid/folder/dock/widget berspan), BadgeMath, WidgetSuggest, GridMath, PanelCards, TaskOps, SettingsCodec,
           BackupCodec, AgendaMath (zona waktu/DST), SearchLogic, TimeFormat, antarmuka Account/Sync
data/      DataStore (pengaturan), file JSON atomik (layout, tugas, widget)
platform/  AppRepository (LauncherApps), UsageRepository, CalendarRepository, ContactsRepository, WidgetController, LockController,
           NotificationBadgeService (badge), ShinAccessibilityService (panel notifikasi/kunci layar)
ui/        Compose: HomeScreen (pager + drag-drop), DrawerScreen, SearchScreen, PanelScreen (kartu), SettingsScreens
LauncherViewModel  satu state holder; MainActivity  izin, widget, file picker
```bash

## Versi 0.6.1: ubah nama aplikasi
- **Ubah nama aplikasi**: tekan lama aplikasi (drawer atau Home) lalu "Ubah nama". Nama kustom tampil di drawer, Home, folder dan pencarian; nama asli di sistem tidak berubah dan bisa dikembalikan ("Nama asli" atau kosongkan). Tersimpan di pengaturan sehingga ikut backup/restore; data rusak dilewati tanpa crash.
- Status verifikasi: logika (`AppLabels`) diuji dengan tes unit; tampilan dialog belum diverifikasi di emulator maupun perangkat fisik.

## Versi 0.6.0: perbaikan bug dan fitur baru
- **Perbaikan bug**: menekan lama latar Home kini batal bila jari bergeser melewati touch slop. Sebelumnya `detectTapGestures` tidak memeriksa slop, sehingga swipe pelan ke atas ikut memunculkan menu latar ("Pengaturan ShinLaunch, Tambah widget...") di atas drawer (terlihat di screenshot emulator).
- **Pintasan aplikasi (App Shortcuts)** di menu tekan-lama aplikasi (drawer dan Home), maksimal 4 per aplikasi. Hanya tampil bila ShinLaunch menjadi launcher bawaan (syarat Android).
- **Kartu Perangkat** di panel: baterai (persen, mengisi daya, suhu), penyimpanan, dan RAM. **Kartu Kalkulator**: kalkulator dan konversi satuan langsung di panel. Keduanya bisa disembunyikan atau dipindah seperti kartu lain; pengguna lama mendapat keduanya di urutan paling bawah.

## Versi 0.5.0: fitur baru
- **Jawaban cepat di pencarian**: kalkulator (`12*3+4`, `20% * 150`, `2^10`, `sqrt(16)`, kurung, `pi`) dan konversi satuan (`5 km to mi`, `100 c ke f`, `1 gb to mb`, panjang/massa/volume/kecepatan/data/waktu/suhu). Dihitung di perangkat; ketuk hasil untuk menyalin. Nomor telepon berawalan 0 tidak dianggap hitungan. Bisa dimatikan di Pengaturan > Pencarian.
- **Mesin pencari web** dapat dipilih: bawaan sistem, Google, DuckDuckGo, Bing, Brave, Ecosia (kueri hanya dikirim saat baris "Cari di web" diketuk).
- **Tiga gestur baru**: aplikasi terbaru, tangkapan layar (Android 9+), dan senter (tanpa izin Kamera). Dua yang pertama memakai layanan Aksesibilitas minimal yang sama.
- **Kunci tata letak Home**: mencegah ikon, folder, dan widget terseret atau terhapus tanpa sengaja (Pengaturan > Grid).
- Judul dan aksen layar pengaturan dicerahkan pada mode gelap agar terbaca (hasil screenshot emulator menunjukkan biru tua terlalu redup).

## Versi 0.4.0: pengaturan bergaya REX
Layar pengaturan memakai kartu bulat per baris (latar abu gelap dan kartu hitam pada mode gelap tanpa warna dinamis), switch Material 3 bercentang, tombol kembali bulat, judul beraksen, chip ikon berwarna per kategori, dan kolom pencarian di halaman utama. Ditambah 7 preset tema (Nord, Dracula, AMOLED Hitam, Samudra, Sakura, Matcha, Lavender) dan 4 warna aksen. APK debug terbaru terbit otomatis di halaman Releases (`debug-latest`) setiap push ke `main`. Belum diverifikasi di perangkat; hanya build dan tes lewat CI.

## Tampilan dan perilaku (v0.3)
- **Home** terisi aplikasi umum saat pertama kali, dengan jam dan tanggal di atas, kolom pencarian "kaca", halaman bertitik, dan dock tanpa label.
- **App drawer**: daftar ber-abjad dengan header huruf menempel dan rel huruf di tepi kanan, tab Semua/Sering dipakai/Baru. Geser ke atas membuka drawer **mengikuti jari**;
  tutup dengan tarik ke bawah dari paling atas daftar, seret/ketuk pegangan, atau tombol Back.
- **Panel (feed)**: header jam + sapaan + foto profil, kolom pencarian, kartu dengan ikon berwarna dan menu tiga titik.
- **Pencarian, pengaturan, dialog aksi** memakai gaya kartu/pil yang konsisten; tema bawaan gelap dengan aksen biru (Fluent-like), tema terang tersedia.
- Animasi lebih cepat (pegas pager lebih kaku, durasi 160-240 ms) dan mengikuti Reduce Motion.
- Uji tampilan otomatis: workflow *UI check (emulator)* menjalankan aplikasi di emulator Android, mengambil screenshot, dan mengujinya (buka/tutup drawer, panel, menu, pengaturan);
  hasilnya di branch `ci-ui`.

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
- **Profil kustom tanpa login**: foto dari galeri (dipotong persegi, disimpan privat), nama, status singkat, warna avatar. Ketuk foto di Panel untuk menu cepat
  (profil, ganti foto, login/sinkron); ketuk foto di halaman Profil untuk mengubahnya.
- **Login Google (opsional)** lewat Credential Manager, lalu **sinkronisasi** pengaturan, urutan kartu, layout, tugas, dan rencana widget ke Google Drive pengguna
  (folder data aplikasi). Konflik selalu ditanyakan; token tidak disimpan. Keluar tidak menghapus data/backup lokal.
- **Widget ikut backup/sinkron sebagai rencana**: setelah restore, widget dipasang ulang satu per satu (sistem bisa meminta izin bind/konfigurasi) dan kembali ke posisi semula bila masih kosong.
- **Izin dan akses**: satu layar yang menampilkan status semua akses dan tombol untuk mengaktifkannya; pada pemakaian pertama ada dialog penjelasan yang bisa dilewati.

Akses khusus (Akses Notifikasi, Aksesibilitas, Usage Access, Device Admin) hanya bisa diaktifkan pengguna lewat layar pengaturan Android; aplikasi tidak bisa mengaktifkannya sendiri.
Pada Android 13+ untuk aplikasi di luar Play Store, tombolnya mungkin abu-abu: buka Info aplikasi ShinLaunch > ⋮ (kanan atas) > **Izinkan setelan terbatas**, lalu ulangi (ada tombol pintasan di Izin dan akses).
Izin runtime (Kalender, Kontak) diminta saat pengguna menekan tombol izin di kartu/pencarian terkait. Catatan: Google Play membatasi pemakaian layanan Aksesibilitas
untuk selain keperluan aksesibilitas; ini relevan hanya jika aplikasi dipublikasikan di sana.

## Belum ada / dibatasi
| Hal | Alasan |
|---|---|
| Login Google & sinkronisasi | Kode sudah ada, tetapi butuh Client ID dari proyek Google Cloud Anda: ikuti `docs/GOOGLE_SETUP.md`. Sebelum itu aplikasi berjalan dalam mode lokal dengan profil kustom. |
| Icon pack | Dilewati sesuai permintaan (bentuk ikon/mask tetap tersedia). |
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

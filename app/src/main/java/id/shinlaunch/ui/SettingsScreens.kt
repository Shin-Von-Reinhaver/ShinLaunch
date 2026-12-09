package id.shinlaunch.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.shinlaunch.LauncherViewModel
import id.shinlaunch.SettingsScreen
import id.shinlaunch.domain.*
import id.shinlaunch.platform.LockController
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsHost(vm: LauncherViewModel, host: HostActions) {
    val screen by vm.screen.collectAsStateWithLifecycle()
    val s = screen ?: return
    BackHandler { if (s == SettingsScreen.ROOT) vm.closeSettings() else vm.openSettings(SettingsScreen.ROOT) }
    val title = when (s) {
        SettingsScreen.ROOT -> "Pengaturan ShinLaunch"
        SettingsScreen.GRID -> "Grid, ikon, dan folder"
        SettingsScreen.THEME -> "Tema"
        SettingsScreen.GESTURES -> "Gestur"
        SettingsScreen.DRAWER -> "App drawer"
        SettingsScreen.PANEL -> "Panel"
        SettingsScreen.ANIMATION -> "Animasi"
        SettingsScreen.BACKUP -> "Backup dan reset"
        SettingsScreen.ABOUT -> "Tentang dan batasan"
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton({ if (s == SettingsScreen.ROOT) vm.closeSettings() else vm.openSettings(SettingsScreen.ROOT) }) {
                        Icon(Icons.Default.ArrowBack, "Kembali")
                    }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            when (s) {
                SettingsScreen.ROOT -> RootSettings(vm)
                SettingsScreen.GRID -> GridSettings(vm)
                SettingsScreen.THEME -> ThemeSettings(vm)
                SettingsScreen.GESTURES -> GestureSettings(vm)
                SettingsScreen.DRAWER -> DrawerSettings(vm)
                SettingsScreen.PANEL -> PanelSettings(vm)
                SettingsScreen.ANIMATION -> AnimationSettings(vm)
                SettingsScreen.BACKUP -> BackupSettings(vm, host)
                SettingsScreen.ABOUT -> AboutSettings(vm, host)
            }
        }
    }
}

// ---------- Komponen ----------

@Composable
private fun NavRow(title: String, subtitle: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.Center) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Header(text: String) {
    Text(text, Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, subtitle: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, null)
    }
}

/** Slider dengan nilai lokal; disimpan saat jari dilepas agar tidak menulis ke disk di tiap gerakan. */
@Composable
private fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, unit: String = "", decimals: Int = 0, onCommit: (Float) -> Unit) {
    var v by remember(value) { mutableFloatStateOf(value) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row {
            Text(title, Modifier.weight(1f))
            Text(if (decimals == 0) "${v.roundToInt()}$unit" else "%.${decimals}f$unit".format(v))
        }
        Slider(v, { v = it }, valueRange = range, onValueChangeFinished = { onCommit(v) }, modifier = Modifier.semantics { contentDescription = title })
    }
}

@Composable
private fun <T> ChoiceRow(title: String, options: List<Pair<String, T>>, selected: T, onSelect: (T) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(title)
        Row(Modifier.horizontalScrollSafe(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (label, value) -> FilterChip(selected == value, { onSelect(value) }, { Text(label) }) }
        }
    }
}

@Composable
private fun Modifier.horizontalScrollSafe(): Modifier = this.then(Modifier.horizontalScroll(rememberScrollState()))

private val AccentChoices = listOf(
    "Biru" to 0xFF3D5AFE, "Hijau" to 0xFF2E7D32, "Oranye" to 0xFFEF6C00, "Ungu" to 0xFF7C4DFF,
    "Merah" to 0xFFD32F2F, "Teal" to 0xFF00897B, "Pink" to 0xFFC2185B, "Hitam" to 0xFF212121,
)

@Composable
private fun ColorRow(title: String, selected: Long, onSelect: (Long) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(title)
        Row(Modifier.horizontalScrollSafe().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AccentChoices.forEach { (name, c) ->
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(Color(c))
                        .border(if (selected == c) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                        .clickable { onSelect(c) }
                        .semantics { contentDescription = if (selected == c) "$name, dipilih" else name },
                )
            }
        }
    }
}

// ---------- Layar ----------

@Composable
private fun RootSettings(vm: LauncherViewModel) {
    NavRow("Grid, ikon, dan folder", "Baris/kolom, dock, ukuran, jarak, margin, bentuk ikon") { vm.openSettings(SettingsScreen.GRID) }
    NavRow("Tema", "Terang/gelap, warna aksen, transparansi, preset") { vm.openSettings(SettingsScreen.THEME) }
    NavRow("Gestur", "Geser atas/bawah/kiri, ketuk dua kali") { vm.openSettings(SettingsScreen.GESTURES) }
    NavRow("App drawer", "Pengurutan, kolom, aplikasi tersembunyi") { vm.openSettings(SettingsScreen.DRAWER) }
    NavRow("Panel", "Urutan dan visibilitas kartu, nama tampilan, agenda") { vm.openSettings(SettingsScreen.PANEL) }
    NavRow("Animasi", "Kecepatan dan Reduce Motion") { vm.openSettings(SettingsScreen.ANIMATION) }
    NavRow("Backup dan reset", "Ekspor/impor file, kembalikan ke bawaan") { vm.openSettings(SettingsScreen.BACKUP) }
    NavRow("Tentang dan batasan", "Izin, fitur yang dibatasi Android") { vm.openSettings(SettingsScreen.ABOUT) }
}

@Composable
private fun GridSettings(vm: LauncherViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    Header("Grid Home")
    SliderRow("Baris", s.rows.toFloat(), 3f..8f) { v -> vm.updateSettings { it.copy(rows = v.roundToInt()) } }
    SliderRow("Kolom", s.cols.toFloat(), 3f..7f) { v -> vm.updateSettings { it.copy(cols = v.roundToInt()) } }
    SliderRow("Ikon di dock", s.dockSlots.toFloat(), 3f..6f) { v -> vm.updateSettings { it.copy(dockSlots = v.roundToInt()) } }
    Header("Ikon dan label")
    SliderRow("Ukuran ikon", s.iconSizeDp.toFloat(), 32f..80f, " dp") { v -> vm.updateSettings { it.copy(iconSizeDp = v.roundToInt()) } }
    SwitchRow("Tampilkan label", s.showLabels) { v -> vm.updateSettings { it.copy(showLabels = v) } }
    SliderRow("Ukuran font label", s.labelSizeSp.toFloat(), 8f..16f, " sp") { v -> vm.updateSettings { it.copy(labelSizeSp = v.roundToInt()) } }
    SliderRow("Jarak antar ikon", s.iconSpacingDp.toFloat(), 0f..24f, " dp") { v -> vm.updateSettings { it.copy(iconSpacingDp = v.roundToInt()) } }
    ChoiceRow("Bentuk ikon", listOf("Lingkaran" to IconShape.CIRCLE, "Squircle" to IconShape.SQUIRCLE, "Membulat" to IconShape.ROUNDED, "Persegi" to IconShape.SQUARE), s.iconShape) { v -> vm.updateSettings { it.copy(iconShape = v) } }
    Header("Margin Home")
    SliderRow("Kiri", s.marginStartDp.toFloat(), 0f..48f, " dp") { v -> vm.updateSettings { it.copy(marginStartDp = v.roundToInt()) } }
    SliderRow("Kanan", s.marginEndDp.toFloat(), 0f..48f, " dp") { v -> vm.updateSettings { it.copy(marginEndDp = v.roundToInt()) } }
    SliderRow("Atas", s.marginTopDp.toFloat(), 0f..96f, " dp") { v -> vm.updateSettings { it.copy(marginTopDp = v.roundToInt()) } }
    SliderRow("Bawah", s.marginBottomDp.toFloat(), 0f..96f, " dp") { v -> vm.updateSettings { it.copy(marginBottomDp = v.roundToInt()) } }
    Header("Folder")
    SliderRow("Kolom di dalam folder", s.folderCols.toFloat(), 2f..5f) { v -> vm.updateSettings { it.copy(folderCols = v.roundToInt()) } }
    ChoiceRow("Ikon pratinjau folder", listOf("4 ikon" to 4, "9 ikon" to 9), s.folderPreviewCount) { v -> vm.updateSettings { it.copy(folderPreviewCount = v) } }
    Text("Jika grid dikecilkan, ikon yang keluar batas dipindahkan otomatis ke sel kosong atau halaman baru.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun ThemeSettings(vm: LauncherViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    var confirmReset by remember { mutableStateOf(false) }
    Header("Mode")
    ChoiceRow("Tema", listOf("Ikuti sistem" to ThemeMode.SYSTEM, "Terang" to ThemeMode.LIGHT, "Gelap" to ThemeMode.DARK), s.themeMode) { v -> vm.updateSettings { it.copy(themeMode = v) } }
    SwitchRow("Warna dinamis (Android 12+)", s.dynamicColor, "Mengambil warna dari wallpaper. Tidak berefek di Android 11 ke bawah.") { v -> vm.updateSettings { it.copy(dynamicColor = v) } }
    if (!s.dynamicColor) ColorRow("Warna aksen", s.accentColor) { c -> vm.updateSettings { it.copy(accentColor = c) } }
    Header("Kartu")
    SliderRow("Transparansi kartu (opasitas)", s.cardOpacity * 100f, 30f..100f, "%") { v -> vm.updateSettings { it.copy(cardOpacity = v / 100f) } }
    SliderRow("Sudut kartu", s.cornerRadiusDp.toFloat(), 0f..36f, " dp") { v -> vm.updateSettings { it.copy(cornerRadiusDp = v.roundToInt()) } }
    Header("Teks di Home")
    ChoiceRow("Warna teks label", listOf("Putih (bawaan)" to 0L, "Hitam" to 0xFF000000, "Kuning" to 0xFFFFEB3B), s.customTextColor) { v -> vm.updateSettings { it.copy(customTextColor = v) } }
    Header("Preset")
    ThemePresets.all.forEach { p ->
        NavRow(p.name, "${p.mode.name.lowercase()} • sudut ${p.cornerRadiusDp} dp • opasitas ${(p.cardOpacity * 100).roundToInt()}%") { vm.updateSettings { ThemePresets.apply(it, p) } }
    }
    TextButton({ confirmReset = true }, Modifier.padding(horizontal = 8.dp)) { Text("Reset tema ke bawaan") }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset tema?") }, text = { Text("Hanya pengaturan tema yang dikembalikan. Grid, gestur, dan layout tidak berubah.") },
            confirmButton = { TextButton({ vm.updateSettings { ThemePresets.resetTheme(it) }; confirmReset = false }) { Text("Reset") } },
            dismissButton = { TextButton({ confirmReset = false }) { Text("Batal") } },
        )
    }
    Text("Wallpaper diganti lewat tekan lama pada Home > Ganti wallpaper (pemilih wallpaper resmi Android, termasuk dari galeri).", Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun GestureSettings(vm: LauncherViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val apps by vm.apps.collectAsStateWithLifecycle()
    var pickAppFor by remember { mutableStateOf<GestureSlot?>(null) }
    val kinds = listOf(
        "Tidak ada" to GestureKind.NONE, "Pencarian" to GestureKind.OPEN_SEARCH, "App drawer" to GestureKind.OPEN_DRAWER,
        "Pengaturan" to GestureKind.OPEN_SETTINGS, "Panel" to GestureKind.OPEN_PANEL, "Kunci layar" to GestureKind.LOCK_SCREEN, "Buka aplikasi" to GestureKind.OPEN_APP,
    )
    val slots = listOf(
        GestureSlot.SWIPE_UP to "Geser ke atas", GestureSlot.SWIPE_DOWN to "Geser ke bawah",
        GestureSlot.SWIPE_LEFT to "Geser kanan ke kiri (di halaman Home terakhir)", GestureSlot.DOUBLE_TAP to "Ketuk dua kali di area kosong",
    )
    slots.forEach { (slot, title) ->
        val cur = s.gestures[slot] ?: GestureAction(GestureKind.NONE)
        ChoiceRow(title, kinds, cur.kind) { k ->
            if (k == GestureKind.OPEN_APP) pickAppFor = slot
            else vm.updateSettings { it.copy(gestures = it.gestures + (slot to GestureAction(k))) }
        }
        if (cur.kind == GestureKind.OPEN_APP) {
            val name = apps.firstOrNull { it.component == cur.arg }?.label ?: "(aplikasi tidak ditemukan)"
            Text("Aplikasi: $name", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
        }
    }
    Text("Geser kiri-ke-kanan dari halaman Home pertama selalu membuka panel.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
    Header("Kunci layar")
    val enabled = remember { mutableStateOf(LockController.isEnabled(ctx)) }
    Text(
        "Gestur Kunci layar memakai Device Admin resmi dengan satu kebijakan (force-lock). Status: ${if (enabled.value) "aktif" else "belum aktif"}. Jika aktif, aplikasi tidak dapat dicopot sebelum hak admin dicabut.",
        Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall,
    )
    Row(Modifier.padding(horizontal = 8.dp)) {
        if (!enabled.value) TextButton({ LockController.lockOrRequest(ctx); enabled.value = LockController.isEnabled(ctx) }) { Text("Aktifkan admin perangkat") }
        else TextButton({ LockController.disable(ctx); enabled.value = LockController.isEnabled(ctx) }) { Text("Cabut hak admin") }
    }
    Text("Membuka panel notifikasi dan mematikan layar tidak tersedia: Android tidak menyediakan API resmi untuk launcher.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)

    pickAppFor?.let { slot ->
        AlertDialog(
            onDismissRequest = { pickAppFor = null },
            title = { Text("Pilih aplikasi") },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(apps, key = { it.component }) { a ->
                        Text(a.label, Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable {
                            vm.updateSettings { it.copy(gestures = it.gestures + (slot to GestureAction(GestureKind.OPEN_APP, a.component))) }
                            pickAppFor = null
                        }.padding(vertical = 12.dp))
                    }
                }
            },
            confirmButton = { TextButton({ pickAppFor = null }) { Text("Batal") } },
        )
    }
}

@Composable
private fun DrawerSettings(vm: LauncherViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    Header("Tampilan")
    ChoiceRow("Urutan", listOf("Nama" to DrawerSort.NAME, "Penggunaan" to DrawerSort.USAGE), s.drawerSort) { v -> vm.updateSettings { it.copy(drawerSort = v) } }
    Text("Urutan Penggunaan memerlukan izin Akses penggunaan; tanpa itu, urutan nama dipakai.", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
    SliderRow("Kolom drawer", s.drawerCols.toFloat(), 3f..6f) { v -> vm.updateSettings { it.copy(drawerCols = v.roundToInt()) } }
    Header("Aplikasi tersembunyi (${s.hiddenApps.size})")
    Text("Aplikasi yang disembunyikan tidak muncul di drawer, pencarian, dan kartu. Matikan sakelar untuk menampilkannya lagi.", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
    apps.forEach { a ->
        SwitchRow(a.label, a.component in s.hiddenApps) { hide -> vm.hideApp(a.component, hide) }
    }
}

@Composable
private fun PanelSettings(vm: LauncherViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val cards by vm.cards.collectAsStateWithLifecycle()
    var name by remember(s.displayName) { mutableStateOf(s.displayName) }
    val titles = mapOf(
        CardId.GREETING to "Sapaan", CardId.CALENDAR to "Agenda", CardId.TASKS to "Tugas", CardId.SCREEN_TIME to "Waktu layar",
        CardId.FREQUENT_APPS to "Sering digunakan", CardId.INSTALLED_APPS to "Aplikasi pilihan", CardId.NEW_ACTIVITY to "Aktivitas baru", CardId.WIDGETS to "Widget",
    )
    Header("Profil lokal")
    OutlinedTextField(
        name, { name = it.take(40) }, singleLine = true, label = { Text("Nama tampilan") },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    )
    TextButton({ vm.updateSettings { it.copy(displayName = name.trim()) } }, Modifier.padding(horizontal = 8.dp)) { Text("Simpan nama") }
    Header("Kartu (urutan dan visibilitas)")
    cards.forEachIndexed { i, c ->
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(titles[c.id] ?: c.id.name, Modifier.weight(1f))
            TextButton({ vm.moveCard(c.id, -1) }, enabled = i > 0) { Text("Naik") }
            TextButton({ vm.moveCard(c.id, 1) }, enabled = i < cards.lastIndex) { Text("Turun") }
            Switch(c.visible, { vm.setCardVisible(c.id, it) }, modifier = Modifier.semantics { contentDescription = "Tampilkan kartu ${titles[c.id]}" })
        }
    }
    Header("Agenda")
    SliderRow("Jumlah acara", s.agendaCount.toFloat(), 1f..10f) { v -> vm.updateSettings { it.copy(agendaCount = v.roundToInt()) }; vm.refreshCalendar() }
    SwitchRow("Tampilkan 7 hari (bukan hari ini saja)", s.agendaRangeWeek) { v -> vm.updateSettings { it.copy(agendaRangeWeek = v) }; vm.refreshCalendar() }
    Text("Kartu cuaca belum ada: membutuhkan provider/API cuaca dan izin lokasi yang belum dikonfigurasi.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun AnimationSettings(vm: LauncherViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    SliderRow("Kecepatan animasi", s.animationSpeed, 0.5f..2f, "x", decimals = 1) { v -> vm.updateSettings { it.copy(animationSpeed = v) } }
    SwitchRow("Reduce Motion", s.reduceMotion, "Mematikan animasi transisi. Juga otomatis aktif jika skala animasi sistem dimatikan.") { v -> vm.updateSettings { it.copy(reduceMotion = v) } }
}

@Composable
private fun BackupSettings(vm: LauncherViewModel, host: HostActions) {
    var confirmReset by remember { mutableStateOf(false) }
    NavRow("Ekspor backup ke file", "Pengaturan, urutan kartu, layout Home, dan tugas. Tanpa kredensial/token.") { host.createBackup() }
    NavRow("Impor backup dari file", "Format dan versi divalidasi; Anda akan diminta konfirmasi sebelum mengganti data.") { host.restoreBackup() }
    NavRow("Kembalikan ke bawaan", "Menghapus layout dan pengaturan. Tugas tidak dihapus.") { confirmReset = true }
    Text("Widget tidak ikut dicadangkan karena ID widget bersifat khusus perangkat.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Kembalikan ke bawaan?") },
            text = { Text("Layout Home, folder, dock, pengaturan, dan urutan kartu akan direset. Sebaiknya ekspor backup dulu.") },
            confirmButton = { TextButton({ vm.resetAll(); confirmReset = false }) { Text("Reset") } },
            dismissButton = { TextButton({ confirmReset = false }) { Text("Batal") } },
        )
    }
}

@Composable
private fun AboutSettings(vm: LauncherViewModel, host: HostActions) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Text("ShinLaunch 0.1.0 — launcher independen dengan identitas visual sendiri. Tidak berafiliasi dengan Microsoft atau Nova Launcher.", Modifier.padding(16.dp))
    NavRow("Jadikan ShinLaunch launcher utama", "Buka pengaturan Aplikasi Home bawaan Android") {
        host.startIntent(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    NavRow("Akses penggunaan", "Diperlukan kartu Waktu layar dan Sering digunakan") { host.startIntent(vm.usageRepo.accessSettingsIntent()) }
    Header("Batasan Android")
    listOf(
        "Panel notifikasi dan mematikan layar tidak dapat dikendalikan launcher tanpa API tersembunyi/aksesibilitas, jadi tidak disediakan.",
        "Badge notifikasi dan icon pack belum diimplementasikan (badge butuh Notification Access).",
        "Widget hanya ditampilkan di kartu Widget pada panel, belum di grid Home.",
        "Login Google dan sinkronisasi belum tersedia: butuh konfigurasi Google/Firebase dan backend.",
        "Cuaca belum tersedia: butuh API cuaca dan izin lokasi.",
        "Sebagian produsen perangkat (OEM) membatasi launcher atau widget pihak ketiga.",
    ).forEach { Text("• $it", Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.bodyMedium) }
}

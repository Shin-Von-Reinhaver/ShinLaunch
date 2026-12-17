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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.graphics.luminance
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.ui.graphics.vector.ImageVector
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
        SettingsScreen.PROFILE -> "Profil dan akun"
        SettingsScreen.GRID -> "Grid, ikon, dan folder"
        SettingsScreen.THEME -> "Tema"
        SettingsScreen.GESTURES -> "Gestur"
        SettingsScreen.DRAWER -> "App drawer"
        SettingsScreen.SEARCH -> "Pencarian"
        SettingsScreen.PANEL -> "Panel"
        SettingsScreen.ANIMATION -> "Animasi"
        SettingsScreen.PERMISSIONS -> "Izin dan akses"
        SettingsScreen.BACKUP -> "Backup dan reset"
        SettingsScreen.ABOUT -> "Tentang dan batasan"
    }
    SettingsTheme(vm) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(
                        { if (s == SettingsScreen.ROOT) vm.closeSettings() else vm.openSettings(SettingsScreen.ROOT) },
                        Modifier.padding(start = 8.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), CircleShape),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali")
                    }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            when (s) {
                SettingsScreen.ROOT -> RootSettings(vm)
                SettingsScreen.PROFILE -> ProfileSettings(vm, host)
                SettingsScreen.GRID -> GridSettings(vm)
                SettingsScreen.THEME -> ThemeSettings(vm)
                SettingsScreen.GESTURES -> GestureSettings(vm)
                SettingsScreen.DRAWER -> DrawerSettings(vm)
                SettingsScreen.SEARCH -> SearchSettings(vm)
                SettingsScreen.PANEL -> PanelSettings(vm)
                SettingsScreen.ANIMATION -> AnimationSettings(vm)
                SettingsScreen.PERMISSIONS -> PermissionSettings(vm, host)
                SettingsScreen.BACKUP -> BackupSettings(vm, host)
                SettingsScreen.ABOUT -> AboutSettings(vm, host)
            }
        }
    }
    }
}

/** Tema layar pengaturan: pada mode gelap tanpa warna dinamis memakai latar abu gelap dan kartu hitam (gaya REX). */
@Composable
private fun SettingsTheme(vm: LauncherViewModel, content: @Composable () -> Unit) {
    val st by vm.settings.collectAsStateWithLifecycle()
    val base = MaterialTheme.colorScheme
    val scheme = if (!st.dynamicColor && base.background.luminance() < 0.2f)
        base.copy(
            background = Color(0xFF121212), surface = Color.Black, surfaceVariant = Color(0xFF1E1E1E),
            primary = androidx.compose.ui.graphics.lerp(base.primary, Color.White, 0.40f),   // judul/aksen terbaca di latar gelap
        )
    else base
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes, content = content)
}

// ---------- Komponen ----------

/** Kartu bulat untuk satu baris pengaturan, dengan jarak kecil antarbaris. */
@Composable
private fun RowCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp).then(modifier),   // klik/riak hanya di dalam kartu
        content = content,
    )
}

@Composable
private fun NavRow(title: String, subtitle: String, icon: ImageVector? = null, tint: Color? = null, onClick: () -> Unit) {
    val chip = tint ?: MaterialTheme.colorScheme.primary
    RowCard(Modifier.clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick)) {
        Row(
            Modifier.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(chip.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = chip)
                }
                Spacer(Modifier.width(16.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (icon != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Header(text: String) {
    Text(text, Modifier.padding(start = 28.dp, top = 20.dp, bottom = 6.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, subtitle: String? = null, onChange: (Boolean) -> Unit) {
    RowCard(Modifier.clip(RoundedCornerShape(18.dp)).clickable { onChange(!checked) }) {
        Row(
            Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(
                checked, null,
                thumbContent = { Icon(if (checked) Icons.Default.Check else Icons.Default.Close, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) },
            )
        }
    }
}

/** Slider dengan nilai lokal; disimpan saat jari dilepas agar tidak menulis ke disk di tiap gerakan. */
@Composable
private fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, unit: String = "", decimals: Int = 0, onCommit: (Float) -> Unit) {
    var v by remember(value) { mutableFloatStateOf(value) }
    RowCard {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row {
                Text(title, Modifier.weight(1f))
                Text(if (decimals == 0) "${v.roundToInt()}$unit" else "%.${decimals}f$unit".format(v), color = MaterialTheme.colorScheme.primary)
            }
            Slider(v, { v = it }, valueRange = range, onValueChangeFinished = { onCommit(v) }, modifier = Modifier.semantics { contentDescription = title })
        }
    }
}

@Composable
private fun <T> ChoiceRow(title: String, options: List<Pair<String, T>>, selected: T, onSelect: (T) -> Unit) {
    RowCard {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(title)
            Row(Modifier.horizontalScrollSafe().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (label, value) ->
                    FilterChip(
                        selected == value, { onSelect(value) }, { Text(label) },
                        shape = RoundedCornerShape(50),
                        leadingIcon = if (selected == value) { { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) } } else null,
                    )
                }
            }
        }
    }
}

@Composable
private fun Modifier.horizontalScrollSafe(): Modifier = this.then(Modifier.horizontalScroll(rememberScrollState()))

private val AccentChoices = listOf(
    "Biru" to 0xFF3D5AFE, "Hijau" to 0xFF2E7D32, "Oranye" to 0xFFEF6C00, "Ungu" to 0xFF7C4DFF,
    "Merah" to 0xFFD32F2F, "Teal" to 0xFF00897B, "Pink" to 0xFFC2185B, "Hitam" to 0xFF212121,
    "Nila" to 0xFF5C6BC0, "Cyan" to 0xFF00ACC1, "Kuning" to 0xFFF9A825, "Lime" to 0xFF7CB342,
)

@Composable
private fun ColorRow(title: String, selected: Long, onSelect: (Long) -> Unit) {
    RowCard {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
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
}

// ---------- Layar ----------

private class RootItem(val title: String, val subtitle: String, val icon: ImageVector, val screen: SettingsScreen, val tint: Color, val keywords: String)

@Composable
private fun RootSettings(vm: LauncherViewModel) {
    val items = listOf(
        RootItem("Profil dan akun", "Foto, nama, login Google, sinkronisasi", Icons.Default.AccountCircle, SettingsScreen.PROFILE, Color(0xFFC59BFF), "akun google foto nama sinkron drive"),
        RootItem("Grid, ikon, dan folder", "Baris/kolom, dock, ukuran, jarak, bentuk ikon", Icons.Default.GridView, SettingsScreen.GRID, Color(0xFF5ED0C7), "grid baris kolom dock ikon folder ukuran"),
        RootItem("Tema", "Terang/gelap, warna aksen, transparansi, preset", Icons.Default.Palette, SettingsScreen.THEME, Color(0xFFFFA8C5), "tema warna gelap terang aksen preset sudut kartu"),
        RootItem("Gestur", "Geser atas/bawah/kiri, ketuk dua kali", Icons.Default.Gesture, SettingsScreen.GESTURES, Color(0xFF8FD16B), "gestur geser ketuk dua kali kunci layar"),
        RootItem("App drawer", "Pengurutan, kolom, aplikasi tersembunyi", Icons.Default.Apps, SettingsScreen.DRAWER, Color(0xFFF2C35B), "drawer aplikasi urut kolom sembunyi"),
        RootItem("Pencarian", "Jawaban cepat (kalkulator, konversi), mesin pencari web", Icons.Default.Search, SettingsScreen.SEARCH, Color(0xFF6BE0A8), "pencarian cari kalkulator konversi satuan mesin web google duckduckgo bing brave"),
        RootItem("Panel", "Urutan dan visibilitas kartu, agenda", Icons.Default.Dashboard, SettingsScreen.PANEL, Color(0xFF7DA7FF), "panel kartu agenda feed tugas cuaca"),
        RootItem("Animasi", "Kecepatan dan Reduce Motion", Icons.Default.Speed, SettingsScreen.ANIMATION, Color(0xFFFFB86B), "animasi kecepatan gerak reduce motion"),
        RootItem("Izin dan akses", "Badge, panel notifikasi, kalender, kontak", Icons.Default.Security, SettingsScreen.PERMISSIONS, Color(0xFFFF8A8A), "izin akses notifikasi badge kalender kontak aksesibilitas"),
        RootItem("Backup dan reset", "Ekspor/impor file, kembalikan ke bawaan", Icons.Default.Backup, SettingsScreen.BACKUP, Color(0xFF6BC7F2), "backup cadangan ekspor impor reset"),
        RootItem("Tentang dan batasan", "Fitur yang dibatasi Android", Icons.Default.Info, SettingsScreen.ABOUT, Color(0xFFB4B9C0), "tentang versi batasan"),
    )
    var query by remember { mutableStateOf("") }
    val words = query.trim().lowercase().split(' ').filter { w -> w.isNotEmpty() }
    val shown = items.filter { item ->
        val hay = "${item.title} ${item.subtitle} ${item.keywords}".lowercase()
        words.all { w -> hay.contains(w) }
    }
    val fieldBg = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    TextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text("Cari pengaturan\u2026") },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = fieldBg, unfocusedContainerColor = fieldBg,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).semantics { contentDescription = "Cari pengaturan" },
    )
    shown.forEach { item -> NavRow(item.title, item.subtitle, item.icon, item.tint) { vm.openSettings(item.screen) } }
    if (shown.isEmpty()) {
        Text("Tidak ada pengaturan yang cocok.", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun GridSettings(vm: LauncherViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    Header("Tata letak")
    SwitchRow("Kunci tata letak Home", s.lockLayout, "Cegah ikon, folder, dan widget terseret atau terhapus tanpa sengaja.") { v -> vm.updateSettings { it.copy(lockLayout = v) } }
    Header("Grid Home")
    SliderRow("Baris", s.rows.toFloat(), 3f..8f) { v -> vm.updateSettings { it.copy(rows = v.roundToInt()) } }
    SliderRow("Kolom", s.cols.toFloat(), 3f..7f) { v -> vm.updateSettings { it.copy(cols = v.roundToInt()) } }
    SliderRow("Ikon di dock", s.dockSlots.toFloat(), 3f..6f) { v -> vm.updateSettings { it.copy(dockSlots = v.roundToInt()) } }
    Header("Ikon dan label")
    SliderRow("Ukuran ikon", s.iconSizeDp.toFloat(), 32f..80f, " dp") { v -> vm.updateSettings { it.copy(iconSizeDp = v.roundToInt()) } }
    SwitchRow("Tampilkan label", s.showLabels) { v -> vm.updateSettings { it.copy(showLabels = v) } }
    SwitchRow("Kolom pencarian di Home", s.showSearchBar) { v -> vm.updateSettings { it.copy(showSearchBar = v) } }
    SwitchRow("Jam dan tanggal di Home", s.showHomeClock) { v -> vm.updateSettings { it.copy(showHomeClock = v) } }
    SliderRow("Ukuran font label", s.labelSizeSp.toFloat(), 8f..16f, " sp") { v -> vm.updateSettings { it.copy(labelSizeSp = v.roundToInt()) } }
    SliderRow("Jarak antar ikon", s.iconSpacingDp.toFloat(), 0f..24f, " dp") { v -> vm.updateSettings { it.copy(iconSpacingDp = v.roundToInt()) } }
    ChoiceRow("Bentuk ikon", listOf("Lingkaran" to IconShape.CIRCLE, "Squircle" to IconShape.SQUIRCLE, "Membulat" to IconShape.ROUNDED, "Persegi" to IconShape.SQUARE), s.iconShape) { v -> vm.updateSettings { it.copy(iconShape = v) } }
    ChoiceRow("Badge notifikasi", listOf("Mati" to BadgeMode.OFF, "Titik" to BadgeMode.DOT, "Angka" to BadgeMode.COUNT), s.badgeMode) { v -> vm.updateSettings { it.copy(badgeMode = v) } }
    Text("Badge butuh Akses Notifikasi (Pengaturan > Izin dan akses).", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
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
        "Pengaturan" to GestureKind.OPEN_SETTINGS, "Panel" to GestureKind.OPEN_PANEL, "Kunci layar" to GestureKind.LOCK_SCREEN,
        "Panel notifikasi" to GestureKind.OPEN_NOTIFICATIONS, "Pengaturan cepat" to GestureKind.OPEN_QUICK_SETTINGS, "Aplikasi terbaru" to GestureKind.OPEN_RECENTS,
        "Tangkapan layar" to GestureKind.TAKE_SCREENSHOT, "Senter" to GestureKind.TOGGLE_FLASHLIGHT, "Buka aplikasi" to GestureKind.OPEN_APP,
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
    Header("Akses yang dibutuhkan gestur")
    val acc by vm.access.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refreshAccess() }
    Text(
        "Panel notifikasi, pengaturan cepat, dan kunci layar (Android 9+) dijalankan lewat layanan Aksesibilitas ShinLaunch yang minimal: tidak membaca isi layar dan tidak merekam apa pun. " +
            "Kunci layar juga bisa memakai admin perangkat. Status: aksesibilitas ${if (acc.accessibility) "aktif" else "belum aktif"}, admin perangkat ${if (acc.deviceAdmin) "aktif" else "belum aktif"}.",
        Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall,
    )
    TextButton({ vm.openSettings(SettingsScreen.PERMISSIONS) }, Modifier.padding(horizontal = 8.dp)) { Text("Kelola izin dan akses") }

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
private fun SearchSettings(vm: LauncherViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    Header("Jawaban cepat")
    SwitchRow("Kalkulator dan konversi satuan", s.smartSearch, "Ketik 12*3+4, 20% * 150, atau 5 km to mi; jawabannya muncul di atas hasil dan bisa disalin dengan sekali ketuk. Dihitung di perangkat.") { v ->
        vm.updateSettings { it.copy(smartSearch = v) }
    }
    Header("Pencarian web")
    ChoiceRow("Mesin pencari", SearchEngine.values().map { it.label to it }, s.searchEngine) { v -> vm.updateSettings { it.copy(searchEngine = v) } }
    Text(
        "Kueri hanya dikirim ke mesin ini saat Anda mengetuk baris \"Cari di web\". \"Bawaan sistem\" memakai aplikasi pencarian bawaan perangkat.",
        Modifier.padding(horizontal = 28.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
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
        CardId.DEVICE to "Perangkat", CardId.CALCULATOR to "Kalkulator",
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
        "Panel notifikasi, pengaturan cepat, dan kunci layar lewat gestur memakai layanan Aksesibilitas minimal (satu-satunya jalur resmi untuk launcher). Layanan ini harus Anda aktifkan sendiri di pengaturan sistem.",
        "Badge notifikasi memakai Akses Notifikasi resmi; hanya jumlah per aplikasi yang dihitung. Notifikasi berjalan (mis. musik) tidak dihitung.",
        "Cuaca ditampilkan lewat widget dari aplikasi cuaca pilihan Anda; ShinLaunch tidak memanggil API cuaca.",
        "Widget bisa ditaruh di grid Home dan di panel. Widget tidak ikut backup karena ID widget khusus perangkat.",
        "Icon pack belum diimplementasikan.",
        "Login Google dan sinkronisasi belum tersedia: butuh konfigurasi Google/Firebase dan backend.",
        "Sebagian produsen perangkat (OEM) membatasi launcher, widget, atau layanan latar belakang pihak ketiga.",
    ).forEach { Text("• $it", Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.bodyMedium) }
}

@Composable
private fun AccessRow(title: String, description: String, granted: Boolean, actionLabel: String, onAction: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(if (granted) "Aktif" else "Belum aktif", style = MaterialTheme.typography.labelLarge, color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onAction) { Text(actionLabel) }
    }
}

@Composable
private fun PermissionSettings(vm: LauncherViewModel, host: HostActions) {
    val a by vm.access.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { vm.refreshAccess() }
    Text("Semua akses bersifat opsional; launcher tetap berfungsi tanpanya. Anda dapat mencabutnya kapan saja di pengaturan sistem. Beberapa akses dibuka lewat layar pengaturan Android, karena sistem tidak mengizinkan aplikasi mengaktifkannya sendiri.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text("Tombol Akses Notifikasi atau Aksesibilitas berwarna abu-abu / tidak bisa diaktifkan?", style = MaterialTheme.typography.titleSmall)
        Text(
            "Android 13+ memblokir akses khusus untuk aplikasi yang dipasang di luar Play Store (setelan terbatas). Perbaikannya: buka Info aplikasi ShinLaunch > ketuk ⋮ (titik tiga kanan atas) > Izinkan setelan terbatas, lalu aktifkan lagi aksesnya.",
            style = MaterialTheme.typography.bodySmall,
        )
        TextButton({ vm.openOwnAppInfo() }) { Text("Buka info aplikasi ShinLaunch") }
    }
    Header("Akses khusus sistem")
    AccessRow(
        "Akses Notifikasi", "Untuk badge jumlah notifikasi di ikon. Hanya menghitung notifikasi per aplikasi; judul dan isi tidak dibaca atau disimpan.",
        a.notifications, if (a.notifications) "Kelola" else "Buka pengaturan Akses Notifikasi",
    ) { vm.openNotificationAccessSettings() }
    AccessRow(
        "Layanan Aksesibilitas ShinLaunch", "Hanya untuk gestur: buka panel notifikasi, pengaturan cepat, dan kunci layar (Android 9+). Tidak membaca isi layar dan tidak merekam apa pun.",
        a.accessibility, if (a.accessibility) "Kelola" else "Buka pengaturan Aksesibilitas",
    ) { vm.openAccessibilitySettings() }
    AccessRow(
        "Admin perangkat (kunci layar)", "Alternatif untuk gestur Kunci layar; hanya kebijakan force-lock. Selama aktif, ShinLaunch tidak bisa dicopot sebelum hak ini dicabut.",
        a.deviceAdmin, if (a.deviceAdmin) "Cabut hak admin" else "Aktifkan admin perangkat",
    ) { if (a.deviceAdmin) { LockController.disable(ctx); vm.refreshAccess() } else LockController.requestAdmin(ctx) }
    AccessRow(
        "Akses penggunaan", "Untuk kartu Waktu layar, Sering digunakan, dan pengurutan drawer berdasarkan penggunaan. Data hanya dibaca di perangkat ini.",
        a.usage, if (a.usage) "Kelola" else "Buka pengaturan Akses penggunaan",
    ) { host.startIntent(vm.usageRepo.accessSettingsIntent()) }
    Header("Izin runtime")
    AccessRow("Kalender", "Untuk kartu Agenda; hanya dibaca di perangkat.", a.calendar, "Izinkan") { host.requestCalendarPermission() }
    AccessRow("Kontak", "Untuk pencarian kontak; kueri tidak dikirim ke mana pun.", a.contacts, "Izinkan") { host.requestContactsPermission() }
}

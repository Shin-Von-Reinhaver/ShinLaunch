package id.shinlaunch.ui

import android.appwidget.AppWidgetHostView
import android.os.Bundle
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Timelapse
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.shinlaunch.CardState
import id.shinlaunch.LauncherViewModel
import id.shinlaunch.SettingsScreen
import id.shinlaunch.data.WidgetEntry
import id.shinlaunch.domain.*
import id.shinlaunch.platform.AppInfo
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun PanelScreen(vm: LauncherViewModel, host: HostActions) {
    val cards by vm.cards.collectAsStateWithLifecycle()
    val now by produceState(System.currentTimeMillis()) {
        while (true) { value = System.currentTimeMillis(); delay(30_000) }
    }
    val bars = WindowInsets.systemBars.asPaddingValues()
    LaunchedEffect(Unit) { vm.refreshPanel() }
    val ids = PanelCards.visibleOrdered(cards)

    Box(Modifier.fillMaxSize()) {
        // Peredam wallpaper agar teks dan kartu tetap terbaca (seperti feed di launcher produktivitas).
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.62f), Color.Black.copy(alpha = 0.50f), Color.Black.copy(alpha = 0.62f))),
            ),
        )
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp, top = bars.calculateTopPadding() + 12.dp, bottom = bars.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { PanelHero(vm, host, now, showGreeting = CardId.GREETING in ids) }
            item { SearchPill("Cari aplikasi, kontak, atau web", Modifier.fillMaxWidth()) { vm.openSearch() } }
            val cardIds = ids.filter { it != CardId.GREETING }
            items(cardIds, key = { it.name }) { id ->
                when (id) {
                    CardId.GREETING -> Unit
                    CardId.WEATHER -> WeatherCard(vm, host)
                    CardId.CALENDAR -> CalendarCard(vm, host, vm.settings.collectAsStateWithLifecycle().value)
                    CardId.TASKS -> TasksCard(vm)
                    CardId.SCREEN_TIME -> ScreenTimeCard(vm, host)
                    CardId.FREQUENT_APPS -> FrequentCard(vm, host)
                    CardId.INSTALLED_APPS -> PinnedAppsCard(vm, vm.settings.collectAsStateWithLifecycle().value.panelApps)
                    CardId.NEW_ACTIVITY -> NewActivityCard(vm, now)
                    CardId.WIDGETS -> WidgetsCard(vm, host)
                    CardId.DEVICE -> DeviceCard(vm)
                    CardId.CALCULATOR -> CalculatorCard(vm)
                }
            }
            if (cardIds.isEmpty()) {
                item {
                    CardShell {
                        Text("Semua kartu disembunyikan.")
                        TextButton({ vm.openSettings(SettingsScreen.PANEL) }) { Text("Atur kartu panel") }
                    }
                }
            }
        }
        // Bayangan di belakang status bar agar jam/ikon status tetap terbaca saat kartu bergulir di bawahnya.
        Box(
            Modifier.fillMaxWidth().height(bars.calculateTopPadding() + 8.dp).align(Alignment.TopStart)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent))),
        )
    }
}

@Composable
private fun CardShell(content: @Composable ColumnScope.() -> Unit) {
    val style = LocalShin.current
    Surface(shape = style.cardShape, color = style.cardColor, shadowElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), content = content)
    }
}

/** Bagian atas feed (tanpa kartu): jam besar, sapaan, tanggal, dan foto profil. */
@Composable
private fun PanelHero(vm: LauncherViewModel, host: HostActions, nowMillis: Long, showGreeting: Boolean) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val account by vm.account.collectAsStateWithLifecycle()
    val avatar by vm.avatar.collectAsStateWithLifecycle()
    val sync by vm.syncStatus.collectAsStateWithLifecycle()
    val zone = ZoneId.systemDefault()
    val at = Instant.ofEpochMilli(nowMillis).atZone(zone)
    val time = remember(at.hour, at.minute) { DateTimeFormatter.ofPattern("HH:mm").format(at) }
    val date = remember(at.toLocalDate()) { DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()).format(at) }
    val name = ProfileLogic.displayName(settings.displayName, account)
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(time, style = MaterialTheme.typography.displaySmall, color = Color.White)
            if (showGreeting) Text(Greeting.text(at.hour, name), style = MaterialTheme.typography.titleMedium, color = Color.White)
            Text(date, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.78f))
            if (account is AccountState.SignedIn) {
                Text(syncLabel(sync, nowMillis), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
            }
        }
        IconButton({ vm.openSettings() }) { Icon(Icons.Default.Settings, "Pengaturan ShinLaunch", tint = Color.White) }
        // Ketuk foto profil: menu cepat (profil, ganti foto, login/sinkron).
        Box {
            Avatar(name, avatar, avatarColorOf(settings), 44.dp, Modifier.clickable(onClickLabel = "Buka menu profil") { menu = true })
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text("Profil saya") }, { menu = false; vm.openSettings(SettingsScreen.PROFILE) })
                DropdownMenuItem({ Text("Ganti foto") }, { menu = false; host.pickAvatar() })
                if (account is AccountState.SignedIn) {
                    DropdownMenuItem({ Text("Sinkronkan sekarang") }, { menu = false; vm.syncNow() })
                } else {
                    DropdownMenuItem({ Text("Login dengan Google") }, { menu = false; if (vm.googleConfigured) vm.signInWithGoogle() else vm.openSettings(SettingsScreen.PROFILE) })
                }
                DropdownMenuItem({ Text("Pengaturan") }, { menu = false; vm.openSettings() })
            }
        }
    }
}

private fun cardIcon(id: CardId): ImageVector = when (id) {
    CardId.GREETING -> Icons.Default.Settings
    CardId.WEATHER -> Icons.Default.WbSunny
    CardId.CALENDAR -> Icons.Default.CalendarMonth
    CardId.TASKS -> Icons.Default.TaskAlt
    CardId.SCREEN_TIME -> Icons.Default.Timelapse
    CardId.FREQUENT_APPS -> Icons.Default.Star
    CardId.INSTALLED_APPS -> Icons.Default.PushPin
    CardId.NEW_ACTIVITY -> Icons.Default.NewReleases
    CardId.WIDGETS -> Icons.Default.Widgets
    CardId.DEVICE -> Icons.Default.BatteryFull
    CardId.CALCULATOR -> Icons.Default.Calculate
}

/** Bingkai kartu: ikon berwarna + judul + menu tiga titik (pindahkan, sembunyikan, pengaturan, aksi tambahan). */
@Composable
private fun CardFrame(
    title: String, id: CardId, vm: LauncherViewModel,
    extra: List<Pair<String, () -> Unit>> = emptyList(),
    content: @Composable ColumnScope.() -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    CardShell {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) { Icon(cardIcon(id), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) }
            Spacer(Modifier.width(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Box {
                IconButton({ open = true }) { Icon(Icons.Default.MoreVert, "Menu kartu $title") }
                DropdownMenu(open, { open = false }) {
                    for ((label, action) in extra) DropdownMenuItem({ Text(label) }, { open = false; action() })
                    DropdownMenuItem({ Text("Pindahkan ke atas") }, { open = false; vm.moveCard(id, -1) })
                    DropdownMenuItem({ Text("Pindahkan ke bawah") }, { open = false; vm.moveCard(id, 1) })
                    DropdownMenuItem({ Text("Sembunyikan kartu") }, { open = false; vm.setCardVisible(id, false) })
                    DropdownMenuItem({ Text("Buka pengaturan panel") }, { open = false; vm.openSettings(SettingsScreen.PANEL) })
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        content()
    }
}

@Composable
private fun <T> StateContent(
    state: CardState<T>, onRetry: () -> Unit,
    noPermission: @Composable () -> Unit, content: @Composable (T) -> Unit,
) {
    when (state) {
        CardState.Loading -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(12.dp)); Text("Memuat…")
        }
        CardState.NoPermission -> noPermission()
        is CardState.Failed -> Column {
            Text(state.message, color = MaterialTheme.colorScheme.error)
            TextButton(onRetry) { Text("Coba lagi") }
        }
        is CardState.Ready -> content(state.data)
    }
}

@Composable
private fun CalendarCard(vm: LauncherViewModel, host: HostActions, settings: LauncherSettings) {
    val state by vm.calendar.collectAsStateWithLifecycle()
    val zone = ZoneId.systemDefault()
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val dayFmt = remember { DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()) }
    CardFrame(
        if (settings.agendaRangeWeek) "Agenda 7 hari" else "Agenda hari ini", CardId.CALENDAR, vm,
        extra = listOf(
            "Muat ulang" to { vm.refreshCalendar() },
            (if (settings.agendaRangeWeek) "Tampilkan hari ini saja" else "Tampilkan 7 hari") to
                { vm.updateSettings { it.copy(agendaRangeWeek = !it.agendaRangeWeek) }; vm.refreshCalendar() },
        ),
    ) {
        StateContent(state, onRetry = { vm.refreshCalendar() }, noPermission = {
            Text("Izin Kalender dipakai hanya untuk menampilkan acara mendatang di kartu ini, dan hanya dibaca di perangkat.")
            Button(host.requestCalendarPermission) { Text("Izinkan akses Kalender") }
        }) { events ->
            if (events.isEmpty()) Text("Tidak ada acara.")
            else events.forEach { e ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .clickable { host.startIntent(vm.calendarRepo.openEventIntent(e.id, e.startMillis, e.endMillis)) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val start = Instant.ofEpochMilli(e.startMillis).atZone(zone)
                    Text(if (e.allDay) "Sepanjang hari" else timeFmt.format(start), Modifier.width(96.dp), style = MaterialTheme.typography.labelLarge)
                    Column {
                        Text(e.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val sub = listOfNotNull(if (settings.agendaRangeWeek) dayFmt.format(start) else null, e.location?.takeIf { it.isNotBlank() })
                        if (sub.isNotEmpty()) Text(sub.joinToString(" • "), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (vm.calendarRepo.hasPermission()) TextButton({ host.startIntent(vm.calendarRepo.openCalendarIntent()) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp)) { Text("Buka Kalender") }
        }
    }
}

@Composable
private fun TasksCard(vm: LauncherViewModel) {
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<TaskItem?>(null) }
    var expanded by remember { mutableStateOf(false) }
    val sorted = TaskOps.sorted(tasks)
    val shown = if (expanded) sorted else sorted.take(6)
    CardFrame("Tugas", CardId.TASKS, vm) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextField(
                input, { input = it }, singleLine = true, placeholder = { Text("Tambah tugas") },
                shape = RoundedCornerShape(24.dp),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                modifier = Modifier.weight(1f),
            )
            IconButton({ vm.addTask(input); input = "" }, enabled = input.isNotBlank()) { Icon(Icons.Default.Add, "Tambah tugas") }
        }
        if (tasks.isEmpty()) Text("Belum ada tugas. Tugas disimpan di perangkat ini.", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
        shown.forEach { t ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(t.done, { vm.toggleTask(t.id) })
                Text(
                    t.title, Modifier.weight(1f).clickable { editing = t },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (t.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (t.done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                )
                IconButton({ vm.deleteTask(t.id) }) { Icon(Icons.Default.Delete, "Hapus tugas ${t.title}") }
            }
        }
        if (sorted.size > 6) TextButton({ expanded = !expanded }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp)) { Text(if (expanded) "Tampilkan lebih sedikit" else "Lihat semua (${sorted.size})") }
    }
    editing?.let { t ->
        var text by remember(t.id) { mutableStateOf(t.title) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Ubah tugas") },
            text = { OutlinedTextField(text, { text = it }, singleLine = true) },
            confirmButton = { TextButton({ vm.editTask(t.id, text); editing = null }) { Text("Simpan") } },
            dismissButton = { TextButton({ editing = null }) { Text("Batal") } },
        )
    }
}

@Composable
private fun UsagePermissionHint(vm: LauncherViewModel, host: HostActions) {
    Text("Kartu ini memakai data penggunaan aplikasi dari Android. Izin khusus \"Akses penggunaan\" harus diaktifkan di pengaturan sistem; data hanya dibaca di perangkat ini.")
    Button({ host.startIntent(vm.usageRepo.accessSettingsIntent()) }) { Text("Buka pengaturan Akses penggunaan") }
}

@Composable
private fun ScreenTimeCard(vm: LauncherViewModel, host: HostActions) {
    val state by vm.screenTime.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val labels = remember(apps) { apps.groupBy { it.packageName }.mapValues { it.value.first().label } }
    CardFrame("Waktu layar hari ini", CardId.SCREEN_TIME, vm, extra = listOf("Muat ulang" to { vm.refreshUsage() })) {
        StateContent(state, onRetry = { vm.refreshUsage() }, noPermission = { UsagePermissionHint(vm, host) }) { st ->
            if (st.top.isEmpty()) Text("Belum ada penggunaan tercatat hari ini.")
            else {
                Text(TimeFormat.duration(st.totalMillis), style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(8.dp))
                val max = st.top.first().foregroundMillis.coerceAtLeast(1L)
                st.top.forEach { u ->
                    Column(Modifier.padding(vertical = 4.dp)) {
                        Row {
                            Text(labels[u.packageName] ?: u.packageName, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(TimeFormat.duration(u.foregroundMillis), style = MaterialTheme.typography.labelLarge)
                        }
                        LinearProgressIndicator(progress = { u.foregroundMillis.toFloat() / max }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun AppRow(vm: LauncherViewModel, apps: List<AppInfo>) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(apps, key = { it.component }) { a ->
            Column(
                Modifier.width(72.dp).clickable { vm.launch(a.component) }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BadgedIcon(a.component, settings.iconSizeDp.dp, LocalBadges.current[id.shinlaunch.domain.BadgeMath.packageOf(a.component)] ?: 0, settings.badgeMode)
                Text(a.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun FrequentCard(vm: LauncherViewModel, host: HostActions) {
    val state by vm.frequent.collectAsStateWithLifecycle()
    val hidden = vm.settings.collectAsStateWithLifecycle().value.hiddenApps
    CardFrame("Sering digunakan", CardId.FREQUENT_APPS, vm, extra = listOf("Muat ulang" to { vm.refreshUsage() })) {
        StateContent(state, onRetry = { vm.refreshUsage() }, noPermission = { UsagePermissionHint(vm, host) }) { list ->
            val visible = list.filter { it.component !in hidden }
            if (visible.isEmpty()) Text("Belum ada data penggunaan 7 hari terakhir.") else AppRow(vm, visible)
        }
    }
}

@Composable
private fun PinnedAppsCard(vm: LauncherViewModel, pinned: List<String>) {
    val apps by vm.apps.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf(false) }
    val byKey = remember(apps) { apps.associateBy { it.component } }
    val chosen = pinned.mapNotNull { byKey[it] }
    CardFrame("Aplikasi pilihan", CardId.INSTALLED_APPS, vm, extra = listOf("Pilih aplikasi" to { picking = true })) {
        if (chosen.isEmpty()) {
            Text("Belum ada aplikasi dipilih.")
            TextButton({ picking = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp)) { Text("Pilih aplikasi") }
        } else AppRow(vm, chosen)
    }
    if (picking) {
        var selection by remember { mutableStateOf(pinned) }
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("Pilih aplikasi") },
            text = {
                androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(apps, key = { it.component }) { a ->
                        val on = a.component in selection
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { selection = if (on) selection - a.component else selection + a.component },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(on, null)
                            Spacer(Modifier.width(8.dp)); Text(a.label)
                        }
                    }
                }
            },
            confirmButton = { TextButton({ vm.updateSettings { it.copy(panelApps = selection) }; picking = false }) { Text("Simpan") } },
            dismissButton = { TextButton({ picking = false }) { Text("Batal") } },
        )
    }
}

@Composable
private fun NewActivityCard(vm: LauncherViewModel, nowMillis: Long) {
    val apps by vm.apps.collectAsStateWithLifecycle()
    val lastUsed by vm.lastUsed.collectAsStateWithLifecycle()
    val hidden = vm.settings.collectAsStateWithLifecycle().value.hiddenApps
    val recent = apps.filter { it.component !in hidden }.sortedByDescending { it.installTime }.take(5)
    CardFrame("Aktivitas baru", CardId.NEW_ACTIVITY, vm) {
        if (recent.isEmpty()) Text("Belum ada aplikasi.")
        recent.forEach { a ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { vm.launch(a.component) }, verticalAlignment = Alignment.CenterVertically) {
                AppIcon(a.component, 36.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(a.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val used = lastUsed[a.packageName]
                    Text(
                        "Dipasang ${TimeFormat.relative(nowMillis, a.installTime)}" +
                            (if (used != null && used > 0) " • dipakai ${TimeFormat.relative(nowMillis, used)}" else ""),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun WidgetsCard(vm: LauncherViewModel, host: HostActions) {
    val widgets by vm.widgets.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf(false) }
    CardFrame("Widget", CardId.WIDGETS, vm, extra = listOf("Tambah widget" to { picking = true })) {
        val mine = widgets.filter { it.slot == "PANEL" }
        if (mine.isEmpty()) Text("Belum ada widget. Widget juga bisa ditaruh langsung di Home: tekan lama area kosong > Tambah widget. Beberapa produsen perangkat membatasi widget pada launcher pihak ketiga.", style = MaterialTheme.typography.bodySmall)
        mine.forEach { w -> WidgetItem(vm, host, w) }
        TextButton({ picking = true }) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(4.dp)); Text("Tambah widget") }
    }
    if (picking) {
        WidgetPickerDialog(vm, weatherFirst = false, onPick = { picking = false; host.addWidget(it, WidgetTarget.PANEL) }, onDismiss = { picking = false })
    }
}

@Composable
private fun WeatherCard(vm: LauncherViewModel, host: HostActions) {
    val widgets by vm.widgets.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf(false) }
    val current = widgets.firstOrNull { it.slot == "WEATHER" }
    CardFrame("Cuaca", CardId.WEATHER, vm, extra = listOf("Ganti widget cuaca" to { picking = true })) {
        if (current == null) {
            Text("Tampilkan cuaca dari aplikasi cuaca Anda lewat widget; ShinLaunch tidak meminta lokasi.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            FilledTonalButton({ picking = true }) { Text("Pilih widget cuaca") }
        } else {
            WidgetItem(vm, host, current)
        }
    }
    if (picking) {
        WidgetPickerDialog(vm, weatherFirst = true, onPick = { picking = false; host.addWidget(it, WidgetTarget.WEATHER) }, onDismiss = { picking = false })
    }
}

@Composable
private fun WidgetItem(vm: LauncherViewModel, host: HostActions, w: WidgetEntry) {
    val view = remember(w.appWidgetId) { host.createWidgetView(w.appWidgetId) }
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(w.provider.substringAfterLast('.'), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box {
                IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "Menu widget") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("Ukuran kecil") }, { menu = false; vm.resizeWidget(w.appWidgetId, 110) })
                    DropdownMenuItem({ Text("Ukuran sedang") }, { menu = false; vm.resizeWidget(w.appWidgetId, 180) })
                    DropdownMenuItem({ Text("Ukuran besar") }, { menu = false; vm.resizeWidget(w.appWidgetId, 280) })
                    DropdownMenuItem({ Text("Hapus widget") }, { menu = false; vm.removeWidget(w.appWidgetId) })
                }
            }
        }
        if (view == null) {
            Text("Widget tidak tersedia lagi (aplikasi mungkin dihapus).", color = MaterialTheme.colorScheme.error)
        } else {
            AndroidView(
                factory = { view },
                update = { v -> (v as? AppWidgetHostView)?.updateAppWidgetSize(Bundle(), 120, w.heightDp, 600, w.heightDp) },
                modifier = Modifier.fillMaxWidth().height(w.heightDp.dp),
            )
        }
    }
}


// ---------- Kartu Perangkat dan Kalkulator ----------

private class BatteryState(val percent: Int, val charging: Boolean, val tempC: Float)

private fun readBattery(i: android.content.Intent?): BatteryState {
    val level = i?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = i?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) ?: 100
    val status = i?.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1) ?: -1
    val temp = (i?.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
    val pct = if (level >= 0 && scale > 0) level * 100 / scale else -1
    val charging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING || status == android.os.BatteryManager.BATTERY_STATUS_FULL
    return BatteryState(pct, charging, temp)
}

@Composable
private fun StatLine(label: String, value: String, fraction: Float) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Row {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LinearProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(6.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(3.dp)),
        )
    }
}

@Composable
private fun DeviceCard(vm: LauncherViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var battery by remember { mutableStateOf(readBattery(null)) }
    DisposableEffect(Unit) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context?, i: android.content.Intent?) { battery = readBattery(i) }
        }
        val sticky = ctx.registerReceiver(receiver, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
        battery = readBattery(sticky)
        onDispose { ctx.unregisterReceiver(receiver) }
    }
    val storage = remember { android.os.StatFs(android.os.Environment.getDataDirectory().path).let { it.totalBytes to it.availableBytes } }
    val ram = remember {
        val mi = android.app.ActivityManager.MemoryInfo()
        (ctx.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager).getMemoryInfo(mi)
        mi.totalMem to mi.availMem
    }
    CardFrame("Perangkat", CardId.DEVICE, vm) {
        val batteryText = if (battery.percent >= 0) {
            "${battery.percent}%" + (if (battery.charging) " \u2022 mengisi daya" else "") + "  \u2022  " + String.format(java.util.Locale.US, "%.1f", battery.tempC) + "\u00B0C"
        } else "Tidak diketahui"
        StatLine("Baterai", batteryText, if (battery.percent >= 0) battery.percent / 100f else 0f)
        val used = storage.first - storage.second
        StatLine("Penyimpanan", "${DeviceFormat.bytes(used)} terpakai dari ${DeviceFormat.bytes(storage.first)}", if (storage.first > 0) used.toFloat() / storage.first else 0f)
        StatLine("RAM", "${DeviceFormat.bytes(ram.second)} tersedia dari ${DeviceFormat.bytes(ram.first)}", if (ram.first > 0) (ram.first - ram.second).toFloat() / ram.first else 0f)
    }
}

@Composable
private fun CalculatorCard(vm: LauncherViewModel) {
    var text by remember { mutableStateOf("") }
    val result = remember(text) { QuickAnswer.evaluate(text) }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    CardFrame("Kalkulator", CardId.CALCULATOR, vm) {
        OutlinedTextField(
            text, { text = it.take(80) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("12*3+4  atau  5 km to mi") },
        )
        if (result != null) {
            Text(
                result.answer, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp).clickable(onClickLabel = "Salin hasil") {
                    clipboard.setText(androidx.compose.ui.text.AnnotatedString(result.answer))
                    vm.emit("Disalin: ${result.answer}")
                },
            )
            Text("Ketuk hasil untuk menyalin", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else if (text.isNotBlank()) {
            Text("Belum bisa dihitung", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

package id.shinlaunch.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.roundToInt
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.shinlaunch.CardState
import id.shinlaunch.LauncherViewModel
import id.shinlaunch.domain.AppSections
import id.shinlaunch.domain.BadgeMath
import id.shinlaunch.domain.DrawerSort
import id.shinlaunch.domain.SearchLogic
import id.shinlaunch.platform.AppInfo
import kotlinx.coroutines.launch

/** Kendali lembar drawer yang mengikuti jari: tarik ke bawah dari atas daftar menutup drawer. */
class SheetControl(
    /** Delta vertikal jari (px); positif = ke bawah (menutup). */
    val onPull: (Float) -> Unit,
    /** Jari lepas; velocityY px/detik (positif = ke bawah). */
    val onSettle: (Float) -> Unit,
    val isFullyOpen: () -> Boolean,
    val close: () -> Unit,
    /** 0..1; dipakai agar jarak status bar ikut membesar saat lembar naik (tanpa celah kosong). */
    val progress: () -> Float = { 1f },
)

private val TabLabels = listOf("Semua", "Sering dipakai", "Baru")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DrawerScreen(vm: LauncherViewModel, host: HostActions, sheet: SheetControl) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val usageRank by vm.usageRank.collectAsStateWithLifecycle()
    val frequent by vm.frequent.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var menuApp by remember { mutableStateOf<AppInfo?>(null) }
    var renameApp by remember { mutableStateOf<AppInfo?>(null) }

    LaunchedEffect(Unit) { vm.refreshUsage() }

    val visible = remember(apps, settings.hiddenApps) { apps.filter { it.component !in settings.hiddenApps } }
    val byUsage = settings.drawerSort == DrawerSort.USAGE && usageRank.isNotEmpty()
    val onLaunch: (AppInfo) -> Unit = { vm.launch(it.component); vm.closeOverlay() }
    val onMenu: (AppInfo) -> Unit = { menuApp = it }

    // Tarik ke bawah saat daftar sudah di paling atas -> lembar ikut turun; lepas -> menutup atau kembali terbuka.
    val nested = remember(sheet) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y < 0f && !sheet.isFullyOpen()) {
                    sheet.onPull(available.y) // sedang tertarik turun: naikkan lembar dulu sebelum daftar bergulir
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    sheet.onPull(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!sheet.isFullyOpen()) { sheet.onSettle(available.y); return available }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (available.y > 1200f) { sheet.onSettle(available.y); return available } // lempar ke bawah dari paling atas
                return Velocity.Zero
            }
        }
    }

    Surface(
        Modifier.fillMaxSize(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.background,
    ) {
        val statusTopPx = WindowInsets.statusBars.getTop(androidx.compose.ui.platform.LocalDensity.current)
        Column(
            Modifier.fillMaxSize().layout { measurable, constraints ->
                val pad = (statusTopPx * sheet.progress().coerceIn(0f, 1f)).roundToInt()
                val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = (constraints.maxHeight - pad).coerceAtLeast(0)))
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, pad) }
            },
        ) {
            // Pegangan: seret ke bawah atau ketuk untuk menutup.
            Box(
                Modifier.fillMaxWidth().height(32.dp)
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { sheet.onPull(it) },
                        onDragStopped = { sheet.onSettle(it) },
                    )
                    .clickable(onClickLabel = "Tutup daftar aplikasi") { sheet.close() }
                    .semantics { contentDescription = "Tutup daftar aplikasi" },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.width(40.dp).height(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outline))
            }

            TextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text("Cari aplikasi") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Default.Close, "Hapus pencarian") } },
                shape = RoundedCornerShape(28.dp),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )

            if (query.isBlank()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TabLabels.forEachIndexed { i, label ->
                        val sel = tab == i
                        Box(
                            Modifier.padding(end = 4.dp).clip(CircleShape)
                                .background(if (sel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                .clickable { tab = i }
                                .heightIn(min = 40.dp).padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label, style = MaterialTheme.typography.labelLarge,
                                color = if (sel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (tab == 0) {
                        TextButton({ vm.updateSettings { it.copy(drawerSort = if (byUsage) DrawerSort.NAME else DrawerSort.USAGE) } }) {
                            Text(if (settings.drawerSort == DrawerSort.USAGE) "Urut: pemakaian" else "Urut: A–Z")
                        }
                    }
                }
            } else Spacer(Modifier.height(8.dp))

            Box(Modifier.weight(1f).fillMaxWidth().nestedScroll(nested)) {
                if (query.isNotBlank()) {
                    FlatGrid(SearchLogic.rank(visible, query) { it.label }, settings.drawerCols, settings.iconSizeDp, "Tidak ada aplikasi yang cocok", onLaunch, onMenu)
                } else when (tab) {
                    0 -> if (byUsage) {
                        FlatGrid(
                            visible.sortedWith(compareByDescending<AppInfo> { usageRank[it.packageName] ?: 0L }.thenBy { it.label.lowercase() }),
                            settings.drawerCols, settings.iconSizeDp, "Belum ada aplikasi", onLaunch, onMenu,
                        )
                    } else AlphabeticList(visible, settings.drawerCols, settings.iconSizeDp, onLaunch, onMenu)
                    1 -> when (val f = frequent) {
                        is CardState.Ready -> FlatGrid(
                            f.data.filter { it.component !in settings.hiddenApps }, settings.drawerCols, settings.iconSizeDp,
                            "Belum ada data penggunaan", onLaunch, onMenu,
                        )
                        CardState.NoPermission -> Column(
                            Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text("Daftar ini memakai data penggunaan aplikasi dari Android. Izin khusus \"Akses penggunaan\" diperlukan; data hanya dibaca di perangkat ini.", textAlign = TextAlign.Center)
                            Spacer(Modifier.height(12.dp))
                            Button({ host.startIntent(vm.usageRepo.accessSettingsIntent()) }) { Text("Buka pengaturan Akses penggunaan") }
                        }
                        is CardState.Failed -> Centered(f.message)
                        CardState.Loading -> Centered("Memuat…")
                    }
                    else -> FlatGrid(
                        visible.sortedByDescending { it.installTime }.take(24), settings.drawerCols, settings.iconSizeDp,
                        "Belum ada aplikasi", onLaunch, onMenu,
                    )
                }
            }
        }
    }

    renameApp?.let { a ->
        RenameAppDialog(
            currentLabel = a.label, originalLabel = vm.originalLabel(a.component).ifEmpty { a.label },
            onSave = { vm.renameApp(a.component, it); renameApp = null },
            onDismiss = { renameApp = null },
        )
    }

    menuApp?.let { a ->
        val shortcuts = androidx.compose.runtime.produceState(emptyList<id.shinlaunch.platform.AppShortcut>(), a.packageName) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { vm.appRepo.shortcutsFor(a.packageName) }
        }.value
        ActionDialog(
            a.label,
            shortcuts.map { sc -> ActionItem(sc.label, Icons.Default.PlayArrow) { vm.appRepo.startShortcut(sc); menuApp = null } } + listOf(
                ActionItem("Tambah ke Home", Icons.Default.Home) { vm.addToHome(a.component); vm.emit("${a.label} ditambahkan ke Home"); menuApp = null },
                ActionItem("Ubah nama", Icons.Default.Edit) { renameApp = a; menuApp = null },
                ActionItem("Sembunyikan dari drawer", Icons.Default.VisibilityOff) { vm.hideApp(a.component, true); menuApp = null },
                ActionItem("Info aplikasi", Icons.Default.Info) { vm.appRepo.openAppInfo(a.component); menuApp = null },
                ActionItem("Copot pemasangan", Icons.Default.Delete, destructive = true) { vm.appRepo.requestUninstall(a.packageName); menuApp = null },
            ),
            onDismiss = { menuApp = null },
        )
    }
}

@Composable
private fun Centered(text: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { Text(text, textAlign = TextAlign.Center) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppCell(a: AppInfo, iconSizeDp: Int, onLaunch: (AppInfo) -> Unit, onMenu: (AppInfo) -> Unit, modifier: Modifier = Modifier) {
    val badge = LocalBadges.current[BadgeMath.packageOf(a.component)] ?: 0
    Column(
        modifier.combinedClickable(onClick = { onLaunch(a) }, onLongClick = { onMenu(a) })
            .semantics { contentDescription = if (badge > 0) "${a.label}, $badge notifikasi" else a.label }
            .padding(vertical = 8.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BadgedIcon(a.component, iconSizeDp.dp, badge, LocalShin.current.settings.badgeMode)
        Text(a.label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun FlatGrid(
    apps: List<AppInfo>, cols: Int, iconSizeDp: Int, emptyText: String,
    onLaunch: (AppInfo) -> Unit, onMenu: (AppInfo) -> Unit,
) {
    if (apps.isEmpty()) { Centered(emptyText); return }
    LazyVerticalGrid(
        columns = GridCells.Fixed(cols), modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 32.dp),
    ) {
        items(apps, key = { it.component }) { a -> AppCell(a, iconSizeDp, onLaunch, onMenu) }
    }
}

/** Daftar ber-abjad dengan header huruf menempel dan rel huruf di tepi kanan untuk lompat cepat. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlphabeticList(
    apps: List<AppInfo>, cols: Int, iconSizeDp: Int,
    onLaunch: (AppInfo) -> Unit, onMenu: (AppInfo) -> Unit,
) {
    if (apps.isEmpty()) { Centered("Belum ada aplikasi"); return }
    val sections = remember(apps) { AppSections.group(apps) { it.label } }
    val indexOf = remember(sections, cols) {
        var i = 0
        buildMap { sections.forEach { (letter, list) -> put(letter, i); i += 1 + (list.size + cols - 1) / cols } }
    }
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = state, modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 8.dp, end = 36.dp, bottom = 32.dp),
        ) {
            sections.forEach { (letter, list) ->
                stickyHeader(key = "h$letter") {
                    Text(
                        letter, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(start = 12.dp, top = 8.dp, bottom = 4.dp),
                    )
                }
                items(list.chunked(cols), key = { row -> "r" + row.first().component }) { row ->
                    Row(Modifier.fillMaxWidth()) {
                        for (i in 0 until cols) {
                            val a = row.getOrNull(i)
                            if (a != null) AppCell(a, iconSizeDp, onLaunch, onMenu, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        if (sections.size > 3) {
            LetterRail(
                letters = sections.map { it.first },
                modifier = Modifier.align(Alignment.CenterEnd),
            ) { letter -> indexOf[letter]?.let { scope.launch { state.scrollToItem(it) } } }
        }
    }
}

@Composable
private fun LetterRail(letters: List<String>, modifier: Modifier = Modifier, onSelect: (String) -> Unit) {
    var h by remember { mutableIntStateOf(1) }
    fun pick(y: Float) = letters[(y / h * letters.size).toInt().coerceIn(0, letters.lastIndex)]
    Column(
        modifier.fillMaxHeight().padding(vertical = 16.dp).width(28.dp).onSizeChanged { h = it.height.coerceAtLeast(1) }
            .pointerInput(letters) { detectVerticalDragGestures { change, _ -> change.consume(); onSelect(pick(change.position.y)) } }
            .pointerInput(letters) { detectTapGestures { onSelect(pick(it.y)) } }
            .semantics { contentDescription = "Lompat ke huruf" },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        letters.forEach { Text(it, fontSize = 10.sp, color = MaterialTheme.colorScheme.primary) }
    }
}

package id.shinlaunch.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.shinlaunch.CardState
import id.shinlaunch.LauncherViewModel
import id.shinlaunch.domain.DrawerSort
import id.shinlaunch.domain.SearchLogic
import id.shinlaunch.platform.AppInfo
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun DrawerScreen(vm: LauncherViewModel, host: HostActions) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val usageRank by vm.usageRank.collectAsStateWithLifecycle()
    val frequent by vm.frequent.collectAsStateWithLifecycle()
    val style = LocalShin.current
    var query by remember { mutableStateOf("") }
    var menuApp by remember { mutableStateOf<AppInfo?>(null) }
    val scope = rememberCoroutineScope()
    val tabs = listOf("Semua", "Sering dipakai", "Baru")
    val pager = rememberPagerState { tabs.size }

    LaunchedEffect(Unit) { vm.refreshUsage() }

    val visible = remember(apps, settings.hiddenApps) { apps.filter { it.component !in settings.hiddenApps } }
    val all = if (settings.drawerSort == DrawerSort.USAGE && usageRank.isNotEmpty())
        visible.sortedWith(compareByDescending<AppInfo> { usageRank[it.packageName] ?: 0L }.thenBy { it.label.lowercase() })
    else visible
    val onLaunch: (AppInfo) -> Unit = { vm.launch(it.component); vm.closeOverlay() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background.copy(alpha = style.settings.cardOpacity)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text("Cari aplikasi") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Default.Close, "Hapus pencarian") }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (query.isNotBlank()) {
                val hits = SearchLogic.rank(visible, query) { it.label }
                AppGrid(hits, settings.drawerCols, settings.iconSizeDp, "Tidak ada aplikasi yang cocok", onLaunch) { menuApp = it }
            } else {
                TabRow(selectedTabIndex = pager.currentPage, containerColor = Color0) {
                    tabs.forEachIndexed { i, t ->
                        Tab(selected = pager.currentPage == i, onClick = { scope.launch { pager.animateScrollToPage(i) } }, text = { Text(t) })
                    }
                }
                HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                    when (page) {
                        0 -> Column {
                            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(settings.drawerSort == DrawerSort.NAME, { vm.updateSettings { it.copy(drawerSort = DrawerSort.NAME) } }, { Text("Nama") })
                                FilterChip(settings.drawerSort == DrawerSort.USAGE, { vm.updateSettings { it.copy(drawerSort = DrawerSort.USAGE) } }, { Text("Penggunaan") })
                            }
                            AppGrid(all, settings.drawerCols, settings.iconSizeDp, "Belum ada aplikasi", onLaunch) { menuApp = it }
                        }
                        1 -> when (val f = frequent) {
                            is CardState.Ready -> AppGrid(
                                f.data.filter { it.component !in settings.hiddenApps }, settings.drawerCols, settings.iconSizeDp,
                                "Belum ada data penggunaan", onLaunch,
                            ) { menuApp = it }
                            CardState.NoPermission -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Daftar ini memakai data penggunaan aplikasi dari Android. Izin khusus \"Akses penggunaan\" diperlukan dan hanya dibaca di perangkat ini.", textAlign = TextAlign.Center)
                                Spacer(Modifier.height(12.dp))
                                Button({ host.startIntent(vm.usageRepo.accessSettingsIntent()) }) { Text("Buka pengaturan Akses penggunaan") }
                            }
                            is CardState.Failed -> Centered(f.message)
                            CardState.Loading -> Centered("Memuat…")
                        }
                        else -> AppGrid(
                            visible.sortedByDescending { it.installTime }.take(24), settings.drawerCols, settings.iconSizeDp,
                            "Belum ada aplikasi", onLaunch,
                        ) { menuApp = it }
                    }
                }
            }
        }
    }

    menuApp?.let { a ->
        AlertDialog(
            onDismissRequest = { menuApp = null },
            title = { Text(a.label) },
            text = {
                Column {
                    DrawerMenuRow("Tambah ke Home") { vm.addToHome(a.component); vm.emit("${a.label} ditambahkan ke Home"); menuApp = null }
                    DrawerMenuRow("Sembunyikan dari drawer") { vm.hideApp(a.component, true); menuApp = null }
                    DrawerMenuRow("Info aplikasi") { vm.appRepo.openAppInfo(a.component); menuApp = null }
                    DrawerMenuRow("Copot pemasangan") { vm.appRepo.requestUninstall(a.packageName); menuApp = null }
                }
            },
            confirmButton = { TextButton({ menuApp = null }) { Text("Tutup") } },
        )
    }
}

private val Color0 = androidx.compose.ui.graphics.Color.Transparent

@Composable
private fun Centered(text: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { Text(text, textAlign = TextAlign.Center) }
}

@Composable
private fun DrawerMenuRow(text: String, onClick: () -> Unit) {
    TextButton(onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(text, Modifier.fillMaxWidth()) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppGrid(
    apps: List<AppInfo>, cols: Int, iconSizeDp: Int, emptyText: String,
    onLaunch: (AppInfo) -> Unit, onMenu: (AppInfo) -> Unit,
) {
    if (apps.isEmpty()) { Centered(emptyText); return }
    val badges = LocalBadges.current
    val badgeMode = LocalShin.current.settings.badgeMode
    LazyVerticalGrid(columns = GridCells.Fixed(cols), modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(8.dp)) {
        items(apps, key = { it.component }) { a ->
            Column(
                Modifier.combinedClickable(onClick = { onLaunch(a) }, onLongClick = { onMenu(a) })
                    .semantics { contentDescription = a.label }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BadgedIcon(a.component, iconSizeDp.dp, badges[id.shinlaunch.domain.BadgeMath.packageOf(a.component)] ?: 0, badgeMode)
                Text(a.label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

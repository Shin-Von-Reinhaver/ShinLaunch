package id.shinlaunch.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import android.appwidget.AppWidgetHostView
import android.os.Bundle
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.shinlaunch.LauncherViewModel
import id.shinlaunch.SettingsScreen
import id.shinlaunch.UiEvent
import id.shinlaunch.domain.*
import id.shinlaunch.platform.AppInfo
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private data class DragState(val item: HomeItem, val pointer: Offset, val moved: Float)

private val Slop = 12.dp
private const val EDGE_DWELL_MS = 600L

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(vm: LauncherViewModel, host: HostActions, drawer: DrawerController) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val layout by vm.layout.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val badges by vm.badges.collectAsStateWithLifecycle()
    val style = LocalShin.current
    val density = LocalDensity.current
    val appsByKey = remember(apps) { apps.associateBy { it.component } }
    val homePages = layout.pageCount
    val pagerState = rememberPagerState(initialPage = 1) { homePages + 1 }
    // Pindah halaman terasa responsif: pegas lebih kaku daripada bawaan.
    val snapSpec = spring<Float>(stiffness = Spring.StiffnessMedium)
    val fling = PagerDefaults.flingBehavior(state = pagerState, snapAnimationSpec = snapSpec)

    var drag by remember { mutableStateOf<DragState?>(null) }
    var menuItem by remember { mutableStateOf<HomeItem?>(null) }
    var renameItem by remember { mutableStateOf<HomeItem?>(null) }
    var openFolderId by remember { mutableStateOf<String?>(null) }
    var backgroundMenu by remember { mutableStateOf(false) }
    var resizeItem by remember { mutableStateOf<HomeItem?>(null) }
    var pickWidget by remember { mutableStateOf(false) }
    var gridRect by remember { mutableStateOf(Rect.Zero) }
    var dockRect by remember { mutableStateOf(Rect.Zero) }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { vm.currentHomePage = (it - 1).coerceAtLeast(0) }
    }

    LaunchedEffect(Unit) {
        vm.events.collect { e ->
            when (e) {
                UiEvent.GoHome -> pagerState.animateScrollToPage(1, animationSpec = snapSpec)
                UiEvent.GoPanel -> pagerState.animateScrollToPage(0, animationSpec = snapSpec)
                is UiEvent.Message -> Unit
            }
        }
    }

    // Geser halaman saat ikon ditahan di tepi layar; halaman baru dibuat bila perlu.
    val edgePx = with(density) { 40.dp.toPx() }
    val edge = drag?.let { d ->
        when {
            d.pointer.x < gridRect.left + edgePx -> -1
            d.pointer.x > gridRect.right - edgePx -> 1
            else -> 0
        }
    } ?: 0
    LaunchedEffect(edge, pagerState.currentPage, homePages) {
        if (edge == 0) return@LaunchedEffect
        delay(EDGE_DWELL_MS)
        val target = pagerState.currentPage + edge
        when {
            target < 1 -> Unit
            target > homePages -> vm.addEmptyPage()
            else -> pagerState.animateScrollToPage(target, animationSpec = snapSpec)
        }
    }

    val bars = WindowInsets.systemBars.asPaddingValues()
    val barTop = bars.calculateTopPadding()
    val barBottom = bars.calculateBottomPadding()
    val barStart = bars.calculateLeftPadding(LayoutDirection.Ltr)
    val barEnd = bars.calculateRightPadding(LayoutDirection.Ltr)
    val dockArea = (settings.iconSizeDp + 24).dp
    val indicatorH = 20.dp
    val searchH = if (settings.showSearchBar) 60.dp else 0.dp
    val clockH = if (settings.showHomeClock) 92.dp else 0.dp
    val gridPad = PaddingValues(
        start = barStart + settings.marginStartDp.dp,
        top = barTop + clockH + settings.marginTopDp.dp,
        end = barEnd + settings.marginEndDp.dp,
        bottom = barBottom + dockArea + indicatorH + searchH + settings.marginBottomDp.dp,
    )
    val slopPx = with(density) { Slop.toPx() }

    fun dropDragged(d: DragState) {
        val p = d.pointer
        if (d.item.type == ItemType.WIDGET) {
            // Pegangan widget ada di pojok kanan atas, jadi sel di bawah jari adalah kolom paling kanan widget.
            if (gridRect.contains(p)) {
                val page = pagerState.currentPage - 1
                val c = GridMath.cellAt(p.x - gridRect.left, p.y - gridRect.top, gridRect.width, gridRect.height, settings.rows, settings.cols)
                if (c != null && page >= 0) vm.moveItem(d.item.id, page, c.first, (c.second - (d.item.spanCols - 1)).coerceAtLeast(0))
            }
            return
        }
        if (dockRect.contains(p)) {
            val c = GridMath.cellAt(p.x - dockRect.left, p.y - dockRect.top, dockRect.width, dockRect.height, 1, settings.dockSlots)
            if (c != null) vm.moveItem(d.item.id, DOCK_PAGE, 0, c.second)
        } else if (gridRect.contains(p)) {
            val page = pagerState.currentPage - 1
            val c = GridMath.cellAt(p.x - gridRect.left, p.y - gridRect.top, gridRect.width, gridRect.height, settings.rows, settings.cols)
            if (c != null && page >= 0) vm.moveItem(d.item.id, page, c.first, c.second)
        }
    }

    @Composable
    fun Cell(item: HomeItem, inDock: Boolean) {
        val label = when (item.type) {
            ItemType.APP -> appsByKey[item.component]?.label.orEmpty()
            ItemType.FOLDER -> item.label ?: LayoutOps.DEFAULT_FOLDER_NAME
            ItemType.WIDGET -> "Widget"
        }
        if (item.type == ItemType.APP && appsByKey[item.component] == null) return
        val startDrag: (Offset) -> Unit = { rootPos ->
            if (settings.lockLayout) vm.emit("Tata letak dikunci. Buka kunci di Pengaturan > Grid") else drag = DragState(item, rootPos, 0f)
        }
        val moveDrag: (Offset) -> Unit = { delta -> drag = drag?.let { it.copy(pointer = it.pointer + delta, moved = it.moved + delta.getDistance()) } }
        val endDrag: () -> Unit = {
            val d = drag
            drag = null
            if (d != null) { if (d.moved < slopPx) menuItem = d.item else dropDragged(d) }
        }
        val cancelDrag: () -> Unit = { drag = null }
        if (item.type == ItemType.WIDGET) {
            HomeWidgetCell(
                item = item, host = host, hidden = drag?.item?.id == item.id,
                onMenu = { if (settings.lockLayout) vm.emit("Tata letak dikunci") else menuItem = item },
                onDragStart = startDrag, onDrag = moveDrag, onDragEnd = endDrag, onDragCancel = cancelDrag,
            )
            return
        }
        val badgeCount = when (item.type) {
            ItemType.APP -> badges[BadgeMath.packageOf(item.component.orEmpty())] ?: 0
            else -> item.children.map { BadgeMath.packageOf(it) }.distinct().sumOf { badges[it] ?: 0 }
        }
        HomeCell(
            item = item, label = label, iconSize = settings.iconSizeDp.dp,
            showLabel = settings.showLabels && !inDock, labelSp = settings.labelSizeSp,
            spacing = settings.iconSpacingDp.dp,
            hidden = drag?.item?.id == item.id,
            previewCount = settings.folderPreviewCount,
            badgeCount = badgeCount, badgeMode = settings.badgeMode,
            onClick = {
                if (item.type == ItemType.APP) item.component?.let { vm.launch(it) } else openFolderId = item.id
            },
            onMenu = { if (settings.lockLayout) vm.emit("Tata letak dikunci") else menuItem = item },
            onDragStart = startDrag, onDrag = moveDrag, onDragEnd = endDrag, onDragCancel = cancelDrag,
        )
    }

    Box(Modifier.fillMaxSize().onGloballyPositioned { rootOrigin = it.positionInRoot() }) {
        // Area drop (tidak menangkap sentuhan): menyamai area grid pada HomePage.
        Box(Modifier.fillMaxSize().padding(gridPad).onGloballyPositioned { gridRect = it.boundsInRoot() })

        // Saat drag, semua halaman tetap tersusun agar halaman asal ikon tidak dibuang ketika layar bergeser.
        HorizontalPager(
            state = pagerState, modifier = Modifier.fillMaxSize(), userScrollEnabled = drag == null, flingBehavior = fling,
            beyondViewportPageCount = if (drag != null) LauncherViewModel.MAX_PAGES else 0,
        ) { page ->
            if (page == 0) {
                PanelScreen(vm, host)
            } else {
                val idx = page - 1
                HomePage(
                    pageIndex = idx, isLastPage = idx == homePages - 1, layout = layout, settings = settings, pad = gridPad, drawer = drawer,
                    isDragging = { drag != null },
                    onSwipe = { dir ->
                        vm.performGesture(when (dir) {
                            SwipeDir.UP -> GestureSlot.SWIPE_UP
                            SwipeDir.DOWN -> GestureSlot.SWIPE_DOWN
                            SwipeDir.LEFT -> GestureSlot.SWIPE_LEFT
                        })
                    },
                    onDoubleTap = { vm.performGesture(GestureSlot.DOUBLE_TAP) },
                    onBackgroundLongPress = { if (settings.lockLayout) vm.emit("Tata letak dikunci. Buka kunci di Pengaturan > Grid") else backgroundMenu = true },
                ) { item -> Cell(item, inDock = false) }
            }
        }

        if (pagerState.currentPage > 0 && settings.showHomeClock) {
            HomeClock(
                Modifier.align(Alignment.TopStart)
                    .graphicsLayer { alpha = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 1f) }
                    .padding(start = barStart + 24.dp, top = barTop + 8.dp, end = barEnd + 24.dp),
                onOpenClock = { host.startIntent(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                onOpenCalendar = { host.startIntent(vm.calendarRepo.openCalendarIntent()) },
            )
        }

        if (pagerState.currentPage > 0) {
            Column(
                Modifier.align(Alignment.BottomCenter)
                    .graphicsLayer { alpha = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 1f) }
                    .padding(start = barStart + 8.dp, end = barEnd + 8.dp, bottom = barBottom + 4.dp),
            ) {
                if (settings.showSearchBar) {
                    SearchPill("Cari aplikasi, kontak, atau web", Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) { vm.openSearch() }
                }
                PageDots(count = homePages, selected = pagerState.currentPage - 1, height = indicatorH)
                Row(
                    Modifier.fillMaxWidth().height(dockArea)
                        .clip(RoundedCornerShape(28.dp))
                        .background(style.glass(0.62f))
                        .onGloballyPositioned { dockRect = it.boundsInRoot() },
                ) {
                    for (slot in 0 until settings.dockSlots) {
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                            layout.items.firstOrNull { it.page == DOCK_PAGE && it.col == slot }?.let { Cell(it, inDock = true) }
                        }
                    }
                }
            }
        }

        // Ikon yang sedang diseret mengikuti jari.
        drag?.takeIf { it.item.type == ItemType.WIDGET }?.let { d ->
            val cw = gridRect.width / settings.cols
            val ch = gridRect.height / settings.rows
            val w = cw * d.item.spanCols
            val h = ch * d.item.spanRows
            val grip = with(density) { 24.dp.toPx() }
            val outline = RoundedCornerShape(16.dp)
            Box(
                Modifier.offset { IntOffset((d.pointer.x - rootOrigin.x - w + grip).roundToInt(), (d.pointer.y - rootOrigin.y - grip).roundToInt()) }
                    .size(with(density) { w.toDp() }, with(density) { h.toDp() })
                    .background(Color.White.copy(alpha = 0.18f), outline)
                    .border(2.dp, Color.White, outline),
            )
        }
        drag?.takeIf { it.item.type != ItemType.WIDGET }?.let { d ->
            val size = settings.iconSizeDp.dp + 12.dp
            val half = with(density) { (size / 2).toPx() }
            Box(
                Modifier.offset { IntOffset((d.pointer.x - rootOrigin.x - half).roundToInt(), (d.pointer.y - rootOrigin.y - half).roundToInt()) }
                    .size(size).graphicsLayer { scaleX = 1.12f; scaleY = 1.12f },
                contentAlignment = Alignment.Center,
            ) {
                if (d.item.type == ItemType.APP) d.item.component?.let { AppIcon(it, settings.iconSizeDp.dp) }
                else FolderPreview(d.item.children, settings.iconSizeDp.dp, settings.folderPreviewCount)
            }
        }
    }

    // ---- Dialog ----
    menuItem?.let { item ->
        val label = if (item.type == ItemType.APP) appsByKey[item.component]?.label.orEmpty() else item.label.orEmpty()
        val pkg = if (item.type == ItemType.APP) appsByKey[item.component]?.packageName else null
        val shortcuts = produceState(emptyList<id.shinlaunch.platform.AppShortcut>(), pkg) {
            value = if (pkg == null) emptyList() else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { vm.appRepo.shortcutsFor(pkg) }
        }.value
        ItemMenuDialog(
            item = item, label = label,
            shortcuts = shortcuts, onShortcut = { sc -> vm.appRepo.startShortcut(sc); menuItem = null },
            onDismiss = { menuItem = null },
            onRemove = { vm.removeItem(item.id); menuItem = null },
            onInfo = { item.component?.let { vm.appRepo.openAppInfo(it) }; menuItem = null },
            onUninstall = { appsByKey[item.component]?.let { vm.appRepo.requestUninstall(it.packageName) }; menuItem = null },
            onOpenFolder = { openFolderId = item.id; menuItem = null },
            onDissolve = { vm.dissolveFolder(item.id); menuItem = null },
            onResize = { resizeItem = item; menuItem = null },
            onRename = { renameItem = item; menuItem = null },
        )
    }

    renameItem?.let { item ->
        val comp = item.component.orEmpty()
        RenameAppDialog(
            currentLabel = appsByKey[comp]?.label.orEmpty(), originalLabel = vm.originalLabel(comp).ifEmpty { appsByKey[comp]?.label.orEmpty() },
            onSave = { vm.renameApp(comp, it); renameItem = null },
            onDismiss = { renameItem = null },
        )
    }

    resizeItem?.let { w ->
        ResizeWidgetDialog(
            item = layout.items.firstOrNull { it.id == w.id } ?: w, maxCols = settings.cols, maxRows = settings.rows,
            onApply = { c, r -> vm.resizeHomeWidget(w.id, c, r); resizeItem = null },
            onDismiss = { resizeItem = null },
        )
    }

    if (pickWidget) {
        WidgetPickerDialog(
            vm, weatherFirst = false,
            onPick = { pickWidget = false; host.addWidget(it, WidgetTarget.HOME) },
            onDismiss = { pickWidget = false },
        )
    }

    openFolderId?.let { id ->
        val folder = layout.items.firstOrNull { it.id == id && it.type == ItemType.FOLDER }
        if (folder == null) openFolderId = null
        else FolderDialog(
            folder = folder, appsByKey = appsByKey, columns = settings.folderCols, iconSize = settings.iconSizeDp.dp,
            onRename = { vm.renameFolder(id, it) },
            onLaunch = { vm.launch(it); openFolderId = null },
            onRemoveFromFolder = { vm.removeFromFolder(id, it) },
            onInfo = { vm.appRepo.openAppInfo(it) },
            onDismiss = { openFolderId = null },
        )
    }

    if (backgroundMenu) {
        ActionDialog(
            "ShinLaunch",
            listOf(
                ActionItem("Pengaturan ShinLaunch", Icons.Default.Settings) { backgroundMenu = false; vm.openSettings(SettingsScreen.ROOT) },
                ActionItem("Tambah widget", Icons.Default.Widgets) { backgroundMenu = false; pickWidget = true },
                ActionItem("Ganti wallpaper", Icons.Default.Wallpaper) { backgroundMenu = false; host.pickWallpaper() },
                ActionItem("Tambah halaman Home", Icons.Default.Add) { backgroundMenu = false; vm.addEmptyPage() },
            ),
            onDismiss = { backgroundMenu = false },
        )
    }
}

@Composable
private fun MenuRow(text: String, onClick: () -> Unit) {
    TextButton(onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(text, Modifier.fillMaxWidth())
    }
}

@Composable
private fun HomePage(
    pageIndex: Int,
    isLastPage: Boolean,
    layout: HomeLayout,
    settings: LauncherSettings,
    pad: PaddingValues,
    drawer: DrawerController,
    isDragging: () -> Boolean,
    onSwipe: (SwipeDir) -> Unit,
    onDoubleTap: () -> Unit,
    onBackgroundLongPress: () -> Unit,
    cell: @Composable (HomeItem) -> Unit,
) {
    val thresholdPx = with(LocalDensity.current) { 72.dp.toPx() }
    val slopPx = with(LocalDensity.current) { 18.dp.toPx() }
    val curSwipe by rememberUpdatedState(onSwipe)
    val curLast by rememberUpdatedState(isLastPage)
    val curDragging by rememberUpdatedState(isDragging)
    val curDouble by rememberUpdatedState(onDoubleTap)
    val curLong by rememberUpdatedState(onBackgroundLongPress)
    Box(
        Modifier.fillMaxSize()
            .observeHomeSwipes(thresholdPx, slopPx, drawer, isBlocked = { curDragging() }) { d -> if (d != SwipeDir.LEFT || curLast) curSwipe(d) }
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { curDouble() }) }
            .pointerInput(Unit) { detectStationaryLongPress { curLong() } },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(pad)) {
            val cellW = maxWidth / settings.cols
            val cellH = maxHeight / settings.rows
            for (item in layout.items) {
                if (item.page != pageIndex) continue
                key(item.id) {
                    Box(Modifier.offset(cellW * item.col, cellH * item.row).size(cellW * item.spanCols, cellH * item.spanRows)) { cell(item) }
                }
            }
        }
    }
}

private class TapGuard { var suppress = false }

@Composable
private fun HomeCell(
    item: HomeItem, label: String, iconSize: Dp, showLabel: Boolean, labelSp: Int, spacing: Dp,
    hidden: Boolean, previewCount: Int, badgeCount: Int, badgeMode: BadgeMode,
    onClick: () -> Unit, onMenu: () -> Unit,
    onDragStart: (Offset) -> Unit, onDrag: (Offset) -> Unit, onDragEnd: () -> Unit, onDragCancel: () -> Unit,
) {
    val style = LocalShin.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    val guard = remember { TapGuard() }
    val curClick by rememberUpdatedState(onClick)
    val curStart by rememberUpdatedState(onDragStart)
    val curDrag by rememberUpdatedState(onDrag)
    val curEnd by rememberUpdatedState(onDragEnd)
    val curCancel by rememberUpdatedState(onDragCancel)
    val curOrigin by rememberUpdatedState(origin)
    Column(
        Modifier.fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() }
            .alpha(if (hidden) 0f else 1f)
            .semantics(mergeDescendants = true) {
                contentDescription = if (badgeCount > 0) "$label, $badgeCount notifikasi" else label
                customActions = listOf(CustomAccessibilityAction("Opsi untuk $label") { onMenu(); true })
            }
            .pointerInput(item.id) {
                detectTapGestures(
                    onPress = { guard.suppress = false },
                    onTap = { if (guard.suppress) guard.suppress = false else curClick() },
                )
            }
            .pointerInput(item.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { offset -> guard.suppress = true; curStart(curOrigin + offset) },
                    onDrag = { change, amount -> change.consume(); curDrag(amount) },
                    onDragEnd = { curEnd() },
                    onDragCancel = { curCancel() },
                )
            }
            .padding(spacing),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box {
            if (item.type == ItemType.APP) item.component?.let { AppIcon(it, iconSize) }
            else FolderPreview(item.children, iconSize, previewCount)
            BadgeMark(badgeCount, badgeMode, Modifier.align(Alignment.TopEnd))
        }
        if (showLabel) {
            Text(
                label, color = style.textOnWallpaper, fontSize = labelSp.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = LocalTextStyle.current.copy(shadow = Shadow(Color.Black.copy(alpha = 0.55f), blurRadius = 6f)),
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
fun FolderPreview(children: List<String>, size: Dp, previewCount: Int) {
    val n = if (previewCount >= 9) 3 else 2
    val pad = 4.dp
    val mini = (size - pad * 2) / n
    Column(
        Modifier.size(size).clip(LocalShin.current.iconShape()).background(Color.White.copy(alpha = 0.28f)).padding(pad),
    ) {
        for (r in 0 until n) {
            Row {
                for (c in 0 until n) {
                    Box(Modifier.size(mini).padding(1.dp)) {
                        children.getOrNull(r * n + c)?.let { AppIcon(it, mini - 2.dp) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PageDots(count: Int, selected: Int, height: Dp) {
    Row(
        Modifier.fillMaxWidth().height(height).semantics { contentDescription = "Halaman ${selected + 1} dari $count" },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until count) {
            val sel = i == selected
            Box(
                Modifier.padding(horizontal = 3.dp).size(if (sel) 8.dp else 6.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = if (sel) 0.95f else 0.5f)),
            )
        }
    }
}

@Composable
private fun ItemMenuDialog(
    item: HomeItem, label: String,
    onDismiss: () -> Unit, onRemove: () -> Unit, onInfo: () -> Unit, onUninstall: () -> Unit,
    onOpenFolder: () -> Unit, onDissolve: () -> Unit, onResize: () -> Unit, onRename: () -> Unit = {},
    shortcuts: List<id.shinlaunch.platform.AppShortcut> = emptyList(), onShortcut: (id.shinlaunch.platform.AppShortcut) -> Unit = {},
) {
    val actions = when (item.type) {
        ItemType.WIDGET -> listOf(
            ActionItem("Ubah ukuran widget", Icons.Default.Widgets, onClick = onResize),
            ActionItem("Hapus widget", Icons.Default.Delete, destructive = true, onClick = onRemove),
        )
        ItemType.APP -> shortcuts.map { sc -> ActionItem(sc.label, Icons.Default.PlayArrow) { onShortcut(sc) } } + listOf(
            ActionItem("Ubah nama", Icons.Default.Edit, onClick = onRename),
            ActionItem("Info aplikasi", Icons.Default.Info, onClick = onInfo),
            ActionItem("Hapus dari Home", Icons.Default.Close, onClick = onRemove),
            ActionItem("Copot pemasangan", Icons.Default.Delete, destructive = true, onClick = onUninstall),
        )
        ItemType.FOLDER -> listOf(
            ActionItem("Buka dan ganti nama folder", Icons.Default.FolderOpen, onClick = onOpenFolder),
            ActionItem("Bubarkan folder", Icons.Default.Close, onClick = onDissolve),
            ActionItem("Hapus folder dari Home", Icons.Default.Delete, destructive = true, onClick = onRemove),
        )
    }
    ActionDialog(label.ifEmpty { "Item" }, actions, onDismiss)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderDialog(
    folder: HomeItem, appsByKey: Map<String, AppInfo>, columns: Int, iconSize: Dp,
    onRename: (String) -> Unit, onLaunch: (String) -> Unit, onRemoveFromFolder: (String) -> Unit,
    onInfo: (String) -> Unit, onDismiss: () -> Unit,
) {
    var name by remember(folder.id) { mutableStateOf(folder.label ?: LayoutOps.DEFAULT_FOLDER_NAME) }
    var childMenu by remember { mutableStateOf<String?>(null) }
    val dismiss = { onRename(name); onDismiss() }
    Dialog(onDismissRequest = dismiss) {
        Surface(shape = LocalShin.current.cardShape, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(16.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(30) }, singleLine = true,
                    label = { Text("Nama folder") }, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                LazyVerticalGrid(columns = GridCells.Fixed(columns), modifier = Modifier.heightIn(max = 360.dp)) {
                    items(folder.children, key = { it }) { comp ->
                        val info = appsByKey[comp]
                        if (info != null) {
                            Column(
                                Modifier.combinedClickable(onClick = { onLaunch(comp) }, onLongClick = { childMenu = comp })
                                    .semantics { contentDescription = info.label }
                                    .padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                AppIcon(comp, iconSize)
                                Text(info.label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(dismiss) { Text("Selesai") }
                }
            }
        }
    }
    childMenu?.let { comp ->
        ActionDialog(
            appsByKey[comp]?.label.orEmpty(),
            listOf(
                ActionItem("Keluarkan dari folder", Icons.Default.Close) { onRemoveFromFolder(comp); childMenu = null },
                ActionItem("Info aplikasi", Icons.Default.Info) { onInfo(comp); childMenu = null },
            ),
            onDismiss = { childMenu = null },
        )
    }
}

@Composable
private fun HomeWidgetCell(
    item: HomeItem, host: HostActions, hidden: Boolean, onMenu: () -> Unit,
    onDragStart: (Offset) -> Unit, onDrag: (Offset) -> Unit, onDragEnd: () -> Unit, onDragCancel: () -> Unit,
) {
    val view = remember(item.appWidgetId) { host.createWidgetView(item.appWidgetId) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val guard = remember { TapGuard() }
    val curMenu by rememberUpdatedState(onMenu)
    val curStart by rememberUpdatedState(onDragStart)
    val curDrag by rememberUpdatedState(onDrag)
    val curEnd by rememberUpdatedState(onDragEnd)
    val curCancel by rememberUpdatedState(onDragCancel)
    val curOrigin by rememberUpdatedState(origin)
    BoxWithConstraints(Modifier.fillMaxSize().padding(2.dp).alpha(if (hidden) 0f else 1f)) {
        val w = maxWidth.value.toInt()
        val h = maxHeight.value.toInt()
        if (view == null) {
            Text("Widget tidak tersedia (aplikasi mungkin dihapus). Gunakan ⋮ untuk menghapus.", color = Color.White, modifier = Modifier.align(Alignment.Center).padding(8.dp))
        } else {
            AndroidView(
                factory = { view },
                update = { v -> (v as? AppWidgetHostView)?.updateAppWidgetSize(Bundle(), w, h, w, h) },
                modifier = Modifier.fillMaxSize(),
            )
        }
        // Pegangan widget: ketuk = menu (ukuran/hapus), tekan lama lalu geser = pindahkan. Area sentuh 48dp.
        Box(
            Modifier.align(Alignment.TopEnd).size(48.dp)
                .onGloballyPositioned { origin = it.positionInRoot() }
                .semantics { contentDescription = "Opsi widget: ubah ukuran, pindahkan, hapus" }
                .pointerInput(item.id) {
                    detectTapGestures(
                        onPress = { guard.suppress = false },
                        onTap = { if (guard.suppress) guard.suppress = false else curMenu() },
                    )
                }
                .pointerInput(item.id) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { offset -> guard.suppress = true; curStart(curOrigin + offset) },
                        onDrag = { change, amount -> change.consume(); curDrag(amount) },
                        onDragEnd = { curEnd() },
                        onDragCancel = { curCancel() },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.MoreVert, contentDescription = null, tint = Color.White)
            }
        }
    }
}

@Composable
private fun ResizeWidgetDialog(item: HomeItem, maxCols: Int, maxRows: Int, onApply: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    var cols by remember(item.id) { mutableIntStateOf(item.spanCols) }
    var rows by remember(item.id) { mutableIntStateOf(item.spanRows) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ubah ukuran widget") },
        text = {
            Column {
                Stepper("Lebar", cols, 1, maxCols) { cols = it }
                Stepper("Tinggi", rows, 1, maxRows) { rows = it }
                Text("Ukuran dalam sel grid. Jika tidak muat di tempat sekarang, widget dipindah ke area kosong di halaman yang sama.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton({ onApply(cols, rows) }) { Text("Terapkan") } },
        dismissButton = { TextButton(onDismiss) { Text("Batal") } },
    )
}

@Composable
private fun Stepper(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$label: $value sel", Modifier.weight(1f))
        TextButton({ onChange((value - 1).coerceAtLeast(min)) }, enabled = value > min) { Text("−") }
        TextButton({ onChange((value + 1).coerceAtMost(max)) }, enabled = value < max) { Text("+") }
    }
}

/** Jam dan tanggal di atas Home (seperti widget jam di launcher produktivitas). Ketuk jam = alarm, ketuk tanggal = kalender. */
@Composable
private fun HomeClock(modifier: Modifier, onOpenClock: () -> Unit, onOpenCalendar: () -> Unit) {
    val style = LocalShin.current
    val now by produceState(System.currentTimeMillis()) {
        while (true) { value = System.currentTimeMillis(); delay(15_000) }
    }
    val at = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault())
    val time = remember(at.hour, at.minute) { java.time.format.DateTimeFormatter.ofPattern("HH:mm").format(at) }
    val date = remember(at.toLocalDate()) {
        java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM", java.util.Locale.getDefault()).format(at)
    }
    val shadow = Shadow(Color.Black.copy(alpha = 0.45f), blurRadius = 10f)
    Column(modifier) {
        Text(
            time, color = style.textOnWallpaper, fontSize = 52.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Light,
            style = LocalTextStyle.current.copy(shadow = shadow),
            modifier = Modifier.clickable(onClickLabel = "Buka jam") { onOpenClock() },
        )
        Text(
            date, color = style.textOnWallpaper.copy(alpha = 0.9f), fontSize = 15.sp,
            style = LocalTextStyle.current.copy(shadow = shadow),
            modifier = Modifier.clickable(onClickLabel = "Buka kalender") { onOpenCalendar() },
        )
    }
}


/**
 * Tekan-lama pada latar yang batal bila jari bergeser melewati touch slop, jari diangkat, atau ada jari kedua.
 * (detectTapGestures tidak memeriksa slop, sehingga swipe pelan ke atas ikut memunculkan menu latar.)
 */
private suspend fun PointerInputScope.detectStationaryLongPress(onLongPress: () -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown()
        val slop = viewConfiguration.touchSlop
        var cancelled = false
        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val event = awaitPointerEvent()
                val c = event.changes.firstOrNull { it.id == down.id }
                if (c == null || c.changedToUpIgnoreConsumed() || c.isConsumed || event.changes.size > 1 ||
                    (c.position - down.position).getDistance() > slop
                ) { cancelled = true; break }
            }
        }
        if (!cancelled) onLongPress()
    }
}

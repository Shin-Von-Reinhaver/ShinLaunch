package id.shinlaunch

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import id.shinlaunch.data.LocalStores
import id.shinlaunch.data.WidgetEntry
import id.shinlaunch.domain.*
import id.shinlaunch.platform.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class Overlay { NONE, DRAWER, SEARCH }

enum class SettingsScreen { ROOT, GRID, THEME, GESTURES, DRAWER, PANEL, ANIMATION, PERMISSIONS, BACKUP, ABOUT }

sealed interface UiEvent {
    data object GoHome : UiEvent
    data object GoPanel : UiEvent
    data class Message(val text: String) : UiEvent
}

/** Status sebuah kartu panel. Tidak pernah berisi data palsu. */
sealed interface CardState<out T> {
    data object Loading : CardState<Nothing>
    data class Ready<T>(val data: T) : CardState<T>
    data object NoPermission : CardState<Nothing>
    data class Failed(val message: String) : CardState<Nothing>
}

/** Status izin dan akses khusus; diperbarui setiap aplikasi kembali ke layar. */
data class AccessStatus(
    val notifications: Boolean = false,
    val accessibility: Boolean = false,
    val deviceAdmin: Boolean = false,
    val usage: Boolean = false,
    val calendar: Boolean = false,
    val contacts: Boolean = false,
)

data class ScreenTime(val totalMillis: Long, val top: List<UsageEntry>)

data class SearchResults(
    val apps: List<AppInfo> = emptyList(),
    val contacts: List<ContactHit> = emptyList(),
    val settings: List<SystemSetting> = emptyList(),
    val url: String? = null,
) {
    val isEmpty get() = apps.isEmpty() && contacts.isEmpty() && settings.isEmpty() && url == null
}

class LauncherViewModel(private val app: Application) : AndroidViewModel(app) {
    private val stores = LocalStores(app)
    val appRepo = AppRepository(app)
    val usageRepo = UsageRepository(app)
    val calendarRepo = CalendarRepository(app)
    val contactsRepo = ContactsRepository(app)
    val widgetController = WidgetController(app)
    val auth: AuthRepository = LocalOnlyAuth()
    val sync: SyncRepository = NoSync()
    private val prefs = app.getSharedPreferences("shin_state", 0)

    val settings: StateFlow<LauncherSettings> =
        stores.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, LauncherSettings())
    val cards: StateFlow<List<CardConfig>> =
        stores.settings.cards.stateIn(viewModelScope, SharingStarted.Eagerly, PanelCards.defaults())

    private val _layout = MutableStateFlow(HomeLayout())
    val layout: StateFlow<HomeLayout> = _layout
    private val _tasks = MutableStateFlow<List<TaskItem>>(emptyList())
    val tasks: StateFlow<List<TaskItem>> = _tasks
    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val apps: StateFlow<List<AppInfo>> = _apps
    private val _widgets = MutableStateFlow<List<WidgetEntry>>(emptyList())
    val widgets: StateFlow<List<WidgetEntry>> = _widgets
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded

    private val _overlay = MutableStateFlow(Overlay.NONE)
    val overlay: StateFlow<Overlay> = _overlay
    private val _screen = MutableStateFlow<SettingsScreen?>(null)
    val screen: StateFlow<SettingsScreen?> = _screen

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events

    // Kartu panel
    private val _calendar = MutableStateFlow<CardState<List<AgendaEvent>>>(CardState.Loading)
    val calendar: StateFlow<CardState<List<AgendaEvent>>> = _calendar
    private val _screenTime = MutableStateFlow<CardState<ScreenTime>>(CardState.Loading)
    val screenTime: StateFlow<CardState<ScreenTime>> = _screenTime
    private val _frequent = MutableStateFlow<CardState<List<AppInfo>>>(CardState.Loading)
    val frequent: StateFlow<CardState<List<AppInfo>>> = _frequent
    private val _lastUsed = MutableStateFlow<Map<String, Long>>(emptyMap())
    val lastUsed: StateFlow<Map<String, Long>> = _lastUsed
    private val _usageRank = MutableStateFlow<Map<String, Long>>(emptyMap())
    val usageRank: StateFlow<Map<String, Long>> = _usageRank

    // Badge notifikasi dan status akses
    val badges: StateFlow<Map<String, Int>> = BadgeStore.counts
    private val _access = MutableStateFlow(AccessStatus())
    val access: StateFlow<AccessStatus> = _access
    private val _showAccessPrompt = MutableStateFlow(false)
    val showAccessPrompt: StateFlow<Boolean> = _showAccessPrompt

    /** Halaman Home yang sedang tampil (0 = pertama); dipakai saat menaruh widget baru. */
    @Volatile var currentHomePage: Int = 0

    // Pencarian
    val searchQuery = MutableStateFlow("")
    private val _results = MutableStateFlow(SearchResults())
    val results: StateFlow<SearchResults> = _results
    private var searchJob: Job? = null

    // Backup: restore menunggu konfirmasi pengguna
    private val _pendingRestore = MutableStateFlow<BackupFile?>(null)
    val pendingRestore: StateFlow<BackupFile?> = _pendingRestore

    init {
        viewModelScope.launch {
            _layout.value = stores.layout.read()
            _tasks.value = stores.tasks.read()
            _widgets.value = stores.widgets.read()
            refreshApps()
            _loaded.value = true
            refreshPanel()
            refreshAccess()
            val a = _access.value
            if (!prefs.getBoolean("access_prompted", false) && (!a.notifications || !a.accessibility)) {
                _showAccessPrompt.value = true
            }
        }
        appRepo.startListening { viewModelScope.launch { refreshApps() } }
    }

    override fun onCleared() {
        appRepo.stopListening()
        super.onCleared()
    }

    fun gridSpec(s: LauncherSettings = settings.value) = GridSpec(s.rows, s.cols, s.dockSlots)

    // ---------- Aplikasi & layout ----------

    suspend fun refreshApps() {
        val list = appRepo.loadApps()
        _apps.value = list
        val keys = list.map { it.component }.toSet()
        var l = _layout.value
        // Aplikasi yang sudah dihapus dari perangkat dibuang dari Home dan folder.
        val installed = l.items.flatMap { listOfNotNull(it.component) + it.children }.distinct()
        for (gone in installed.filter { it !in keys }) l = LayoutOps.removeComponent(l, gone)
        if (!prefs.getBoolean("seeded", false) && list.isNotEmpty()) {
            l = seedDock(l, list)
            prefs.edit().putBoolean("seeded", true).apply()
        }
        setLayout(LayoutOps.trimPages(l))
    }

    /** Dock awal: telepon, pesan, browser, kamera bila ditemukan. Aplikasi lain tetap di app drawer. */
    private fun seedDock(start: HomeLayout, apps: List<AppInfo>): HomeLayout {
        val pm = app.packageManager
        val keys = apps.map { it.component }.toSet()
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
            Intent(MediaStore.ACTION_IMAGE_CAPTURE),
        )
        var l = start
        val grid = gridSpec()
        var slot = 0
        for (i in intents) {
            if (slot >= grid.dockSlots) break
            val ri = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo ?: continue
            val key = android.content.ComponentName(ri.packageName, ri.name).flattenToString()
            val match = if (key in keys) key else apps.firstOrNull { it.packageName == ri.packageName }?.component
            if (match == null || LayoutOps.containsComponent(l, match)) continue
            l = l.copy(items = l.items + HomeItem(java.util.UUID.randomUUID().toString(), ItemType.APP, DOCK_PAGE, 0, slot, component = match))
            slot++
        }
        return l
    }

    private fun setLayout(new: HomeLayout) {
        if (new == _layout.value) return
        _layout.value = new
        viewModelScope.launch { stores.layout.write(new) }
    }

    private fun mutateLayout(t: (HomeLayout) -> HomeLayout) = setLayout(t(_layout.value))

    fun moveItem(id: String, page: Int, row: Int, col: Int) = mutateLayout { LayoutOps.move(it, id, page, row, col, gridSpec()) }
    fun removeItem(id: String) {
        _layout.value.items.firstOrNull { it.id == id && it.type == ItemType.WIDGET }?.let { widgetController.deleteId(it.appWidgetId) }
        mutateLayout { LayoutOps.trimPages(LayoutOps.remove(it, id)) }
    }

    fun resizeHomeWidget(id: String, spanCols: Int, spanRows: Int) {
        val before = _layout.value
        mutateLayout { LayoutOps.resizeWidget(it, id, spanCols, spanRows, gridSpec()) }
        val after = _layout.value.items.firstOrNull { it.id == id }
        if (_layout.value == before && after != null && (after.spanCols != spanCols || after.spanRows != spanRows)) {
            emit("Tidak ada ruang untuk ukuran itu di halaman ini")
        }
    }

    /** Widget baru di grid Home: ukuran awal dihitung dari ukuran minimum widget dan perkiraan ukuran sel. */
    fun addHomeWidget(appWidgetId: Int, provider: String, minWidthPx: Int, minHeightPx: Int) {
        val dm = app.resources.displayMetrics
        val d = dm.density
        val s = settings.value
        val cellW = (dm.widthPixels / d - s.marginStartDp - s.marginEndDp) / s.cols
        val dockArea = s.iconSizeDp + (if (s.showLabels) 20 else 0) + 40
        val cellH = (dm.heightPixels / d - 72f - s.marginTopDp - s.marginBottomDp - dockArea) / s.rows
        val sc = GridMath.spanFor(minWidthPx / d, cellW)
        val sr = GridMath.spanFor(minHeightPx / d, cellH)
        mutateLayout { LayoutOps.addWidget(it, appWidgetId, provider, sc, sr, gridSpec(), preferredPage = currentHomePage) }
        emit("Widget ditambahkan ke Home. Ubah ukuran lewat tombol ⋮ di widget.")
    }
    fun renameFolder(id: String, name: String) = mutateLayout { LayoutOps.renameFolder(it, id, name) }
    fun removeFromFolder(folderId: String, component: String) = mutateLayout { LayoutOps.removeFromFolder(it, folderId, component, gridSpec()) }
    fun addToHome(component: String) = mutateLayout { LayoutOps.addApp(it, component, gridSpec()) }

    fun addEmptyPage() = mutateLayout { l ->
        val lastUsed = l.items.any { it.page == l.pageCount - 1 }
        if (l.pageCount < MAX_PAGES && lastUsed) l.copy(pageCount = l.pageCount + 1) else l
    }

    /** Folder dibubarkan: isinya kembali ke Home sebagai aplikasi biasa. */
    fun dissolveFolder(id: String) {
        val folder = _layout.value.items.firstOrNull { it.id == id } ?: return
        var l = LayoutOps.remove(_layout.value, id)
        for (c in folder.children) l = LayoutOps.addApp(l, c, gridSpec(), preferredPage = folder.page.coerceAtLeast(0))
        setLayout(LayoutOps.trimPages(l))
    }

    // ---------- Pengaturan ----------

    fun updateSettings(t: (LauncherSettings) -> LauncherSettings) {
        viewModelScope.launch {
            stores.settings.update(t)
            val s = stores.settings.settings.first()
            mutateLayout { LayoutOps.trimPages(LayoutOps.fit(it, gridSpec(s))) }
        }
    }

    fun setCards(c: List<CardConfig>) { viewModelScope.launch { stores.settings.setCards(c) } }
    fun moveCard(id: CardId, delta: Int) = setCards(PanelCards.move(cards.value, id, delta))
    fun setCardVisible(id: CardId, v: Boolean) = setCards(PanelCards.setVisible(cards.value, id, v))

    fun hideApp(component: String, hidden: Boolean) = updateSettings {
        it.copy(hiddenApps = if (hidden) it.hiddenApps + component else it.hiddenApps - component)
    }

    /** Reset layout + pengaturan + kartu. Tugas pengguna tidak dihapus. */
    fun resetAll() {
        viewModelScope.launch {
            stores.settings.replaceAll(LauncherSettings(), PanelCards.defaults())
            _layout.value = HomeLayout()
            stores.layout.write(HomeLayout())
            prefs.edit().putBoolean("seeded", false).apply()
            refreshApps()
            emit("Pengaturan dan layout dikembalikan ke bawaan")
        }
    }

    // ---------- Akses khusus ----------

    fun refreshAccess() {
        _access.value = AccessStatus(
            notifications = BadgeStore.isAccessGranted(app),
            accessibility = ShinAccessibilityService.isEnabled(app),
            deviceAdmin = LockController.isEnabled(app),
            usage = usageRepo.hasAccess(),
            calendar = calendarRepo.hasPermission(),
            contacts = contactsRepo.hasPermission(),
        )
        NotificationBadgeService.requestRebindIfGranted(app)
    }

    fun dismissAccessPrompt() {
        prefs.edit().putBoolean("access_prompted", true).apply()
        _showAccessPrompt.value = false
    }

    fun openSystemSettings(action: String) {
        runCatching { app.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { emit("Pengaturan tidak dapat dibuka di perangkat ini") }
    }

    fun openNotificationAccessSettings() = openSystemSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    fun openAccessibilitySettings() = openSystemSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)

    /** Menjalankan tindakan global lewat layanan aksesibilitas; bila belum aktif, jelaskan dan buka pengaturannya. */
    private fun globalAction(run: () -> Boolean) {
        if (run()) return
        if (!ShinAccessibilityService.isEnabled(app)) {
            emit("Aktifkan layanan Aksesibilitas ShinLaunch agar gestur ini berfungsi")
            openAccessibilitySettings()
        } else {
            emit("Layanan sedang menyambung, coba lagi sebentar lagi")
        }
    }

    // ---------- Overlay & navigasi ----------

    fun openDrawer() { _overlay.value = Overlay.DRAWER }
    fun openSearch() { searchQuery.value = ""; _results.value = SearchResults(); _overlay.value = Overlay.SEARCH }
    fun closeOverlay() { _overlay.value = Overlay.NONE }
    fun openSettings(s: SettingsScreen = SettingsScreen.ROOT) { _screen.value = s }
    fun closeSettings() { _screen.value = null }

    fun onHomePressed() {
        _overlay.value = Overlay.NONE
        _screen.value = null
        _events.tryEmit(UiEvent.GoHome)
    }

    fun emit(text: String) { _events.tryEmit(UiEvent.Message(text)) }

    fun performGesture(slot: GestureSlot) {
        val a = settings.value.gestures[slot] ?: return
        when (a.kind) {
            GestureKind.NONE -> Unit
            GestureKind.OPEN_SEARCH -> openSearch()
            GestureKind.OPEN_DRAWER -> openDrawer()
            GestureKind.OPEN_SETTINGS -> openSettings()
            GestureKind.OPEN_PANEL -> _events.tryEmit(UiEvent.GoPanel)
            GestureKind.LOCK_SCREEN -> if (!LockController.lockOrRequest(app)) emit("Aktifkan admin perangkat untuk mengunci layar")
            GestureKind.OPEN_NOTIFICATIONS -> globalAction { ShinAccessibilityService.openNotifications() }
            GestureKind.OPEN_QUICK_SETTINGS -> globalAction { ShinAccessibilityService.openQuickSettings() }
            GestureKind.OPEN_APP -> a.arg?.let { if (!appRepo.launch(it)) emit("Aplikasi tidak dapat dibuka") }
        }
    }

    fun launch(component: String) { if (!appRepo.launch(component)) emit("Aplikasi tidak dapat dibuka") }

    // ---------- Tugas ----------

    private fun mutateTasks(t: (List<TaskItem>) -> List<TaskItem>) {
        val new = t(_tasks.value)
        if (new == _tasks.value) return
        _tasks.value = new
        viewModelScope.launch { stores.tasks.write(new) }
    }

    fun addTask(title: String) = mutateTasks { TaskOps.add(it, title, System.currentTimeMillis()) }
    fun editTask(id: String, title: String) = mutateTasks { TaskOps.edit(it, id, title) }
    fun toggleTask(id: String) = mutateTasks { TaskOps.toggle(it, id) }
    fun deleteTask(id: String) = mutateTasks { TaskOps.delete(it, id) }

    // ---------- Data kartu ----------

    fun refreshPanel() {
        refreshCalendar()
        refreshUsage()
    }

    fun refreshCalendar() {
        viewModelScope.launch {
            _calendar.value = CardState.Loading
            val s = settings.value
            if (!calendarRepo.hasPermission()) { _calendar.value = CardState.NoPermission; return@launch }
            val ev = calendarRepo.upcoming(s.agendaRangeWeek, s.agendaCount)
            _calendar.value = if (ev == null) CardState.Failed("Tidak dapat membaca kalender") else CardState.Ready(ev)
        }
    }

    fun refreshUsage() {
        viewModelScope.launch {
            _screenTime.value = CardState.Loading
            _frequent.value = CardState.Loading
            if (!usageRepo.hasAccess()) {
                _screenTime.value = CardState.NoPermission
                _frequent.value = CardState.NoPermission
                _usageRank.value = emptyMap()
                _lastUsed.value = emptyMap()
                return@launch
            }
            val today = usageRepo.today()
            _screenTime.value = if (today == null) CardState.Failed("Tidak dapat membaca data penggunaan")
            else CardState.Ready(ScreenTime(today.sumOf { it.foregroundMillis }, today.take(5)))
            val week = usageRepo.lastDays(7)
            if (week == null) {
                _frequent.value = CardState.Failed("Tidak dapat membaca data penggunaan")
            } else {
                val byPkg = _apps.value.groupBy { it.packageName }
                _usageRank.value = week.associate { it.packageName to it.foregroundMillis }
                _lastUsed.value = week.associate { it.packageName to it.lastUsed }
                _frequent.value = CardState.Ready(week.mapNotNull { byPkg[it.packageName]?.firstOrNull() }.take(8))
            }
        }
    }

    fun onPermissionResult() { refreshCalendar(); refreshUsage(); onSearchQuery(searchQuery.value) }

    // ---------- Pencarian ----------

    fun onSearchQuery(q: String) {
        searchQuery.value = q
        searchJob?.cancel()
        if (q.isBlank()) { _results.value = SearchResults(); return }
        searchJob = viewModelScope.launch {
            val hidden = settings.value.hiddenApps
            val appHits = SearchLogic.rank(_apps.value.filter { it.component !in hidden }, q) { it.label }.take(8)
            val settingHits = SearchLogic.matchSettings(q).take(4)
            val url = if (SearchLogic.looksLikeUrl(q)) SearchLogic.normalizeUrl(q) else null
            _results.value = SearchResults(appHits, emptyList(), settingHits, url)
            val contacts = contactsRepo.search(q)
            _results.value = SearchResults(appHits, contacts, settingHits, url)
        }
    }

    // ---------- Backup ----------

    suspend fun writeBackupTo(uri: Uri): Boolean = runCatching {
        val b = BackupFile(
            createdAt = System.currentTimeMillis(),
            settings = SettingsCodec.toMap(settings.value),
            cards = PanelCards.encode(cards.value),
            layout = _layout.value,
            tasks = _tasks.value,
        )
        app.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(BackupCodec.encode(b).toByteArray()) }
    }.isSuccess

    suspend fun readBackupFrom(uri: Uri) {
        val text = runCatching { app.contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) } }.getOrNull()
        when (val r = if (text == null) BackupResult.Invalid("File tidak dapat dibaca") else BackupCodec.decode(text)) {
            is BackupResult.Ok -> _pendingRestore.value = r.backup
            is BackupResult.Invalid -> emit(r.reason)
        }
    }

    fun cancelRestore() { _pendingRestore.value = null }

    fun confirmRestore() {
        val b = _pendingRestore.value ?: return
        _pendingRestore.value = null
        viewModelScope.launch {
            val s = SettingsCodec.fromMap(b.settings)
            stores.settings.replaceAll(s, PanelCards.decode(b.cards))
            // Aplikasi yang tidak terpasang di perangkat ini dibuang dari layout hasil restore.
            val keys = _apps.value.map { it.component }.toSet()
            var l = b.layout
            val referenced = l.items.flatMap { listOfNotNull(it.component) + it.children }.distinct()
            for (gone in referenced.filter { it !in keys }) l = LayoutOps.removeComponent(l, gone)
            l = LayoutOps.trimPages(LayoutOps.fit(LayoutOps.withoutWidgets(l), gridSpec(s)))
            _layout.value = l
            stores.layout.write(l)
            _tasks.value = b.tasks
            stores.tasks.write(b.tasks)
            prefs.edit().putBoolean("seeded", true).apply()
            emit("Backup dipulihkan. Widget tidak ikut dipulihkan; tambahkan ulang bila perlu.")
        }
    }

    // ---------- Widget ----------

    fun addWidgetEntry(id: Int, provider: String, slot: String = "PANEL") {
        val new = _widgets.value + WidgetEntry(id, provider, slot = slot)
        _widgets.value = new
        viewModelScope.launch { stores.widgets.write(new) }
    }

    /** Kartu Cuaca hanya menampung satu widget; yang lama diganti. */
    fun setWeatherWidget(id: Int, provider: String) {
        _widgets.value.filter { it.slot == "WEATHER" }.forEach { widgetController.deleteId(it.appWidgetId) }
        val new = _widgets.value.filterNot { it.slot == "WEATHER" } + WidgetEntry(id, provider, heightDp = 180, slot = "WEATHER")
        _widgets.value = new
        viewModelScope.launch { stores.widgets.write(new) }
    }

    fun removeWidget(id: Int) {
        widgetController.deleteId(id)
        val new = _widgets.value.filterNot { it.appWidgetId == id }
        _widgets.value = new
        viewModelScope.launch { stores.widgets.write(new) }
    }

    fun resizeWidget(id: Int, heightDp: Int) {
        val new = _widgets.value.map { if (it.appWidgetId == id) it.copy(heightDp = heightDp) else it }
        _widgets.value = new
        viewModelScope.launch { stores.widgets.write(new) }
    }

    companion object {
        const val MAX_PAGES = 8
    }
}

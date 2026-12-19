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
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class Overlay { NONE, DRAWER, SEARCH }

enum class SettingsScreen { ROOT, PROFILE, GRID, THEME, GESTURES, DRAWER, SEARCH, PANEL, ANIMATION, PERMISSIONS, BACKUP, ABOUT }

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

/** Pilihan pengguna saat data cloud berbeda dengan data di perangkat. */
data class SyncPrompt(val backup: BackupFile, val cloudModified: Long, val conflict: Boolean, val fileId: String)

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
    val profileRepo = ProfileRepository(app)
    private val drive = DriveClient()
    private val acct = app.getSharedPreferences("shin_account", 0)

    /** Jembatan ke API Google yang butuh Activity; diisi MainActivity. */
    @Volatile var google: GoogleBridge? = null
    val googleConfigured: Boolean get() = GoogleConfig.isConfigured

    private val _account = MutableStateFlow<AccountState>(loadAccount())
    val account: StateFlow<AccountState> = _account
    private val _syncStatus = MutableStateFlow<SyncStatus>(if (_account.value is AccountState.SignedIn) SyncStatus.Idle else SyncStatus.NotAvailable)
    val syncStatus: StateFlow<SyncStatus> = _syncStatus
    private val _avatar = MutableStateFlow<ImageBitmap?>(null)
    val avatar: StateFlow<ImageBitmap?> = _avatar
    private val _syncPrompt = MutableStateFlow<SyncPrompt?>(null)
    val syncPrompt: StateFlow<SyncPrompt?> = _syncPrompt
    private var autoSyncDone = false

    // Widget yang menunggu dipasang ulang setelah restore/sinkronisasi (dikerjakan MainActivity satu per satu).
    private val widgetRestoreQueue = ArrayDeque<WidgetBackup>()
    val widgetRestoreRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val prefs = app.getSharedPreferences("shin_state", 0)

    val settings: StateFlow<LauncherSettings> =
        stores.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, LauncherSettings())
    val cards: StateFlow<List<CardConfig>> =
        stores.settings.cards.stateIn(viewModelScope, SharingStarted.Eagerly, PanelCards.defaults())

    private val _layout = MutableStateFlow(HomeLayout())
    val layout: StateFlow<HomeLayout> = _layout
    private val _tasks = MutableStateFlow<List<TaskItem>>(emptyList())
    val tasks: StateFlow<List<TaskItem>> = _tasks
    /** Daftar aplikasi dari sistem dengan nama asli; [_apps] adalah daftar yang sama dengan nama buatan pengguna terpasang. */
    private var rawApps: List<AppInfo> = emptyList()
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
        // nama aplikasi buatan pengguna: pasang ulang pada daftar aplikasi setiap kali berubah
        viewModelScope.launch {
            settings.map { it.appLabels }.distinctUntilChanged().collect { _apps.value = relabel(rawApps, it) }
        }
        viewModelScope.launch {
            _layout.value = stores.layout.read()
            _tasks.value = stores.tasks.read()
            _widgets.value = stores.widgets.read()
            _avatar.value = profileRepo.load()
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
        rawApps = list
        _apps.value = relabel(list, settings.value.appLabels)
        val keys = list.map { it.component }.toSet()
        var l = _layout.value
        // Aplikasi yang sudah dihapus dari perangkat dibuang dari Home dan folder.
        val installed = l.items.flatMap { listOfNotNull(it.component) + it.children }.distinct()
        for (gone in installed.filter { it !in keys }) l = LayoutOps.removeComponent(l, gone)
        if (!prefs.getBoolean("seeded", false) && list.isNotEmpty()) {
            l = seedHome(seedDock(l, list), list)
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

    private fun touchLocal() { acct.edit().putLong("local_modified", System.currentTimeMillis()).apply() }

    /** Halaman Home awal berisi aplikasi umum (kalender, foto, jam, pengaturan, dst.) supaya tidak kosong. */
    private fun seedHome(start: HomeLayout, apps: List<AppInfo>): HomeLayout {
        val grid = gridSpec()
        val priority = listOf(
            "calendar", "photos", "gallery", "clock", "settings", "contacts", "files", "documentsui",
            "vending", "play store", "maps", "youtube", "gmail", "calculator", "music", "drive", "keep", "docs",
        )
        fun rank(a: AppInfo): Int {
            val i = priority.indexOfFirst { a.packageName.contains(it, true) || a.label.contains(it, true) }
            return if (i < 0) Int.MAX_VALUE else i
        }
        val candidates = apps.filter { !LayoutOps.containsComponent(start, it.component) }
            .sortedWith(compareBy<AppInfo>({ rank(it) }, { it.label.lowercase() }))
            .take(grid.cols * 3)
        var l = start
        for (a in candidates) l = LayoutOps.addApp(l, a.component, grid)
        return l
    }

    private fun setLayout(new: HomeLayout) {
        if (new == _layout.value) return
        touchLocal()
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
            touchLocal()
            val s = stores.settings.settings.first()
            mutateLayout { LayoutOps.trimPages(LayoutOps.fit(it, gridSpec(s))) }
        }
    }

    fun setCards(c: List<CardConfig>) { touchLocal(); viewModelScope.launch { stores.settings.setCards(c) } }
    fun moveCard(id: CardId, delta: Int) = setCards(PanelCards.move(cards.value, id, delta))
    fun setCardVisible(id: CardId, v: Boolean) = setCards(PanelCards.setVisible(cards.value, id, v))

    private fun relabel(list: List<AppInfo>, labels: Map<String, String>): List<AppInfo> =
        if (labels.isEmpty()) list else list.map { a -> labels[a.component]?.let { a.copy(label = it) } ?: a }

    /** Nama asli aplikasi dari sistem (tanpa nama kustom). */
    fun originalLabel(component: String): String = rawApps.firstOrNull { it.component == component }?.label.orEmpty()

    /** Ubah nama tampilan aplikasi; kosong atau sama dengan nama asli mengembalikan nama asli. */
    fun renameApp(component: String, raw: String) = updateSettings {
        it.copy(appLabels = AppLabels.with(it.appLabels, component, raw, originalLabel(component)))
    }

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

    // ---------- Profil dan akun ----------

    private fun loadAccount(): AccountState {
        val email = acct.getString("email", null) ?: return AccountState.LocalOnly
        return AccountState.SignedIn(acct.getString("name", "").orEmpty(), email, acct.getString("photo", null))
    }

    fun setProfileName(name: String) = updateSettings { it.copy(displayName = ProfileLogic.clampName(name.trim())) }
    fun setProfileStatus(text: String) = updateSettings { it.copy(profileStatus = ProfileLogic.clampStatus(text.trim())) }
    fun setAvatarColor(color: Long) = updateSettings { it.copy(avatarColor = color) }

    fun setAvatar(uri: Uri) {
        viewModelScope.launch {
            if (profileRepo.saveCustom(uri)) { _avatar.value = profileRepo.load(); emit("Foto profil diperbarui") }
            else emit("Foto tidak dapat dipakai")
        }
    }

    fun removeCustomAvatar() {
        profileRepo.clearCustom()
        viewModelScope.launch { _avatar.value = profileRepo.load() }
    }

    fun signInWithGoogle() {
        if (!googleConfigured) { emit("Login Google belum dikonfigurasi di build ini"); return }
        viewModelScope.launch {
            when (val r = google?.signIn() ?: SignInResult.Failure("Layar belum siap, coba lagi")) {
                is SignInResult.Success -> {
                    val a = r.state
                    acct.edit().putString("name", a.displayName).putString("email", a.email).putString("photo", a.photoUrl)
                        .putLong("last_cloud", 0L).putLong("last_sync", 0L).apply()
                    _account.value = a
                    _syncStatus.value = SyncStatus.Idle
                    emit("Masuk sebagai ${a.email}")
                    a.photoUrl?.let { if (profileRepo.downloadGoogle(it)) _avatar.value = profileRepo.load() }
                }
                SignInResult.Cancelled -> Unit
                is SignInResult.Failure -> emit(r.message)
            }
        }
    }

    /** Keluar tidak menghapus data lokal maupun backup. */
    fun signOut() {
        viewModelScope.launch {
            google?.signOut()
            acct.edit().remove("name").remove("email").remove("photo").putLong("last_cloud", 0L).putLong("last_sync", 0L).apply()
            profileRepo.clearGoogle()
            _account.value = AccountState.LocalOnly
            _syncStatus.value = SyncStatus.NotAvailable
            _syncPrompt.value = null
            _avatar.value = profileRepo.load()
            emit("Anda keluar. Data dan backup di perangkat ini tetap ada.")
        }
    }

    // ---------- Sinkronisasi (Google Drive, folder data aplikasi) ----------

    fun autoSyncIfEnabled() {
        if (autoSyncDone || _account.value !is AccountState.SignedIn) return
        autoSyncDone = true
        viewModelScope.launch {
            if (stores.settings.settings.first().autoSync) syncNow(silent = true)
        }
    }

    private fun markSynced(cloudModified: Long) {
        val now = System.currentTimeMillis()
        acct.edit().putLong("last_cloud", cloudModified).putLong("last_sync", now).apply()
        _syncStatus.value = SyncStatus.Synced(now)
    }

    private suspend fun requireToken(silent: Boolean): String? {
        return when (val t = google?.driveToken() ?: TokenResult.Failed("Layar belum siap, coba lagi")) {
            is TokenResult.Ok -> t.token
            TokenResult.Cancelled -> { _syncStatus.value = SyncStatus.Idle; if (!silent) emit("Izin Google Drive dibatalkan"); null }
            is TokenResult.Failed -> { _syncStatus.value = SyncStatus.Failed(t.message); if (!silent) emit(t.message); null }
        }
    }

    fun syncNow(silent: Boolean = false) {
        if (_account.value !is AccountState.SignedIn) { if (!silent) emit("Masuk dengan Google dulu"); return }
        if (_syncStatus.value is SyncStatus.Syncing) return
        viewModelScope.launch {
            _syncStatus.value = SyncStatus.Syncing
            try {
                val token = requireToken(silent) ?: return@launch
                val remote = drive.find(token)
                val decision = SyncMath.decide(
                    remote?.modifiedMillis, acct.getLong("last_cloud", 0L), acct.getLong("local_modified", 0L), acct.getLong("last_sync", 0L),
                )
                when (decision) {
                    SyncDecision.NOTHING -> markSynced(remote?.modifiedMillis ?: 0L)
                    SyncDecision.UPLOAD -> {
                        val up = drive.upload(token, remote?.id, BackupCodec.encode(buildBackup()))
                        markSynced(up.modifiedMillis)
                    }
                    SyncDecision.DOWNLOAD, SyncDecision.CONFLICT -> {
                        val text = drive.download(token, remote!!.id)
                        when (val d = BackupCodec.decode(text)) {
                            is BackupResult.Ok -> {
                                _syncPrompt.value = SyncPrompt(d.backup, remote.modifiedMillis, decision == SyncDecision.CONFLICT, remote.id)
                                _syncStatus.value = SyncStatus.Idle
                            }
                            is BackupResult.Invalid -> _syncStatus.value = SyncStatus.Failed("Data cloud tidak valid: ${d.reason}")
                        }
                    }
                }
            } catch (e: Exception) {
                _syncStatus.value = SyncStatus.Failed(e.message ?: "Sinkronisasi gagal")
                if (!silent) emit("Sinkronisasi gagal: ${e.message}")
            }
        }
    }

    /** Pengguna memilih data mana yang dipakai saat cloud dan perangkat berbeda. */
    fun resolveSync(useCloud: Boolean) {
        val p = _syncPrompt.value ?: return
        _syncPrompt.value = null
        viewModelScope.launch {
            _syncStatus.value = SyncStatus.Syncing
            try {
                if (useCloud) {
                    applyBackup(p.backup)
                    markSynced(p.cloudModified)
                    emit("Data cloud diterapkan")
                } else {
                    val token = requireToken(false) ?: return@launch
                    val up = drive.upload(token, p.fileId, BackupCodec.encode(buildBackup()))
                    markSynced(up.modifiedMillis)
                    emit("Data perangkat ini diunggah ke cloud")
                }
            } catch (e: Exception) {
                _syncStatus.value = SyncStatus.Failed(e.message ?: "Sinkronisasi gagal")
                emit("Sinkronisasi gagal: ${e.message}")
            }
        }
    }

    fun cancelSyncPrompt() { _syncPrompt.value = null }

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

    /** Info aplikasi ShinLaunch: dari sini menu ⋮ memuat "Izinkan setelan terbatas" (Android 13+, aplikasi di luar Play Store). */
    fun openOwnAppInfo() {
        runCatching {
            app.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure { emit("Info aplikasi tidak dapat dibuka") }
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
            GestureKind.OPEN_RECENTS -> globalAction { ShinAccessibilityService.openRecents() }
            GestureKind.TAKE_SCREENSHOT -> globalAction { ShinAccessibilityService.takeScreenshot() }
            GestureKind.TOGGLE_FLASHLIGHT -> if (!Flashlight.toggle(app)) emit("Senter tidak tersedia di perangkat ini")
            GestureKind.OPEN_APP -> a.arg?.let { if (!appRepo.launch(it)) emit("Aplikasi tidak dapat dibuka") }
        }
    }

    fun launch(component: String) { if (!appRepo.launch(component)) emit("Aplikasi tidak dapat dibuka") }

    // ---------- Tugas ----------

    private fun mutateTasks(t: (List<TaskItem>) -> List<TaskItem>) {
        val new = t(_tasks.value)
        if (new == _tasks.value) return
        touchLocal()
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
            else {
                val known = _apps.value.map { it.packageName }.toSet() // hanya aplikasi yang punya ikon di drawer, tanpa ShinLaunch
                val list = today.filter { it.packageName in known }
                CardState.Ready(ScreenTime(list.sumOf { it.foregroundMillis }, list.take(5)))
            }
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

    /** Snapshot untuk backup file dan sinkronisasi cloud. ID widget khusus perangkat, jadi widget disimpan sebagai rencana. */
    fun buildBackup(): BackupFile {
        val panel = _widgets.value.map {
            WidgetBackup(provider = it.provider, slot = it.slot, heightDp = it.heightDp)
        }
        return BackupFile(
            createdAt = System.currentTimeMillis(),
            settings = SettingsCodec.toMap(settings.value),
            cards = PanelCards.encode(cards.value),
            layout = LayoutOps.withoutWidgets(_layout.value),
            tasks = _tasks.value,
            widgets = WidgetBackups.fromLayout(_layout.value) + panel,
        )
    }

    suspend fun writeBackupTo(uri: Uri): Boolean = runCatching {
        val b = buildBackup()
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
            applyBackup(b)
            emit("Backup dipulihkan. Widget dipasang ulang satu per satu; ikuti permintaan sistem jika muncul.")
        }
    }

    /** Menerapkan backup (file atau cloud). Widget lama dilepas lalu widget dari backup dipasang ulang lewat antrean. */
    private suspend fun applyBackup(b: BackupFile) {
        val s = SettingsCodec.fromMap(b.settings)
        stores.settings.replaceAll(s, PanelCards.decode(b.cards))
        // Lepas widget lama; id lama tidak berlaku lagi setelah restore.
        _layout.value.items.filter { it.type == ItemType.WIDGET }.forEach { widgetController.deleteId(it.appWidgetId) }
        _widgets.value.forEach { widgetController.deleteId(it.appWidgetId) }
        _widgets.value = emptyList()
        stores.widgets.write(emptyList())
        // Aplikasi yang tidak terpasang di perangkat ini dibuang dari layout hasil restore.
        val keys = _apps.value.map { it.component }.toSet()
        var l = LayoutOps.withoutWidgets(b.layout)
        val referenced = l.items.flatMap { listOfNotNull(it.component) + it.children }.distinct()
        for (gone in referenced.filter { it !in keys }) l = LayoutOps.removeComponent(l, gone)
        // pageCount dipertahankan agar widget bisa kembali ke halaman semula.
        l = LayoutOps.fit(l, gridSpec(s)).let { it.copy(pageCount = maxOf(it.pageCount, b.layout.pageCount)) }
        touchLocal()
        _layout.value = l
        stores.layout.write(l)
        _tasks.value = b.tasks
        stores.tasks.write(b.tasks)
        prefs.edit().putBoolean("seeded", true).apply()
        widgetRestoreQueue.clear()
        widgetRestoreQueue.addAll(b.widgets)
        if (b.widgets.isNotEmpty()) widgetRestoreRequests.tryEmit(Unit)
    }

    fun nextWidgetRestore(): WidgetBackup? = widgetRestoreQueue.removeFirstOrNull()

    /** Widget Home hasil restore ditaruh di posisi semula bila masih kosong. */
    fun restoreHomeWidget(id: Int, w: WidgetBackup) = mutateLayout {
        LayoutOps.addWidgetAt(it, id, w.provider, w.page, w.row, w.col, w.spanCols, w.spanRows, gridSpec())
    }

    fun restorePanelWidget(id: Int, w: WidgetBackup) {
        if (w.slot == "WEATHER") setWeatherWidget(id, w.provider) else addWidgetEntry(id, w.provider, "PANEL")
        resizeWidget(id, w.heightDp)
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

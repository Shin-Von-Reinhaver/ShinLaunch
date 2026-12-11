package id.shinlaunch

import android.Manifest
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import id.shinlaunch.domain.WidgetBackup
import id.shinlaunch.platform.GoogleAuth
import id.shinlaunch.platform.WidgetController
import id.shinlaunch.ui.HostActions
import id.shinlaunch.ui.LauncherRoot
import id.shinlaunch.ui.LocalIconLoader
import id.shinlaunch.ui.ShinTheme
import id.shinlaunch.ui.WidgetTarget
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: LauncherViewModel by viewModels()

    private var pendingWidgetId = -1
    private var pendingProvider: AppWidgetProviderInfo? = null
    private var pendingTarget = WidgetTarget.PANEL
    private var pendingRestoreItem: WidgetBackup? = null
    private lateinit var googleAuth: GoogleAuth
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    private val consentLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        if (::googleAuth.isInitialized) googleAuth.onConsentResult(r.resultCode == RESULT_OK, r.data)
    }
    private val avatarPicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.setAvatar(uri)
    }

    private val bindLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val p = pendingProvider ?: return@registerForActivityResult
        if (r.resultCode == RESULT_OK) continueWidget(pendingWidgetId, p)
        else { vm.widgetController.deleteId(pendingWidgetId); clearPending() }
    }
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { vm.onPermissionResult() }
    private val createDoc = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) lifecycleScope.launch {
            vm.emit(if (vm.writeBackupTo(uri)) "Backup disimpan" else "Gagal menyimpan backup")
        }
    }
    private val openDoc = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) lifecycleScope.launch { vm.readBackupFrom(uri) }
    }

    private val hostActions by lazy {
        HostActions(
            requestCalendarPermission = { permissionLauncher.launch(Manifest.permission.READ_CALENDAR) },
            requestContactsPermission = { permissionLauncher.launch(Manifest.permission.READ_CONTACTS) },
            startIntent = { safeStart(it) },
            addWidget = { info, target -> addWidget(info, target) },
            createWidgetView = { vm.widgetController.createView(this, it) },
            createBackup = { createDoc.launch("shinlaunch-backup.json") },
            restoreBackup = { openDoc.launch(arrayOf("*/*")) },
            pickAvatar = { avatarPicker.launch("image/*") },
            pickWallpaper = { safeStart(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Pilih wallpaper")) },
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        googleAuth = GoogleAuth(this) { sender -> consentLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
        vm.google = googleAuth
        lifecycleScope.launch { vm.widgetRestoreRequests.collect { restoreNextWidget() } }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            ShinTheme(settings) {
                CompositionLocalProvider(LocalIconLoader provides { c -> vm.appRepo.icon(c, 192) }) {
                    LauncherRoot(vm, hostActions)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        vm.widgetController.startListening()
        vm.autoSyncIfEnabled()
    }

    override fun onDestroy() {
        if (vm.google === googleAuth) vm.google = null
        super.onDestroy()
    }

    override fun onStop() {
        vm.widgetController.stopListening()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        vm.refreshPanel() // izin Usage Access/Kalender mungkin baru diubah di layar sistem
        vm.refreshAccess() // Akses Notifikasi/Aksesibilitas/Admin perangkat mungkin baru diubah
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) vm.onHomePressed()
    }

    private fun safeStart(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            vm.emit("Tidak ada aplikasi yang dapat membuka ini")
        } catch (e: SecurityException) {
            vm.emit("Tidak diizinkan membuka ini")
        }
    }

    // ---- Widget: bind (izin) -> konfigurasi (jika ada) -> simpan ----

    private fun addWidget(p: AppWidgetProviderInfo, target: WidgetTarget) {
        val c = vm.widgetController
        val id = c.allocateId()
        pendingWidgetId = id
        pendingProvider = p
        pendingTarget = target
        if (c.tryBind(id, p.provider)) continueWidget(id, p)
        else bindLauncher.launch(c.bindPermissionIntent(id, p.provider))
    }

    private fun continueWidget(id: Int, p: AppWidgetProviderInfo) {
        val c = vm.widgetController
        if (c.needsConfigure(id)) {
            runCatching { c.startConfigure(this, id, WidgetController.REQUEST_CONFIGURE) }.onFailure {
                c.deleteId(id); clearPending(); vm.emit("Widget tidak dapat dikonfigurasi")
            }
        } else {
            finishWidget(id, p)
        }
    }

    private fun finishWidget(id: Int, p: AppWidgetProviderInfo) {
        val provider = p.provider.flattenToString()
        val restore = pendingRestoreItem
        if (restore != null) {
            if (restore.slot == "HOME") vm.restoreHomeWidget(id, restore) else vm.restorePanelWidget(id, restore)
            clearPending()
            return
        }
        when (pendingTarget) {
            WidgetTarget.HOME -> vm.addHomeWidget(id, provider, p.minWidth, p.minHeight)
            WidgetTarget.WEATHER -> vm.setWeatherWidget(id, provider)
            WidgetTarget.PANEL -> vm.addWidgetEntry(id, provider, "PANEL")
        }
        clearPending()
    }

    private fun clearPending() {
        pendingWidgetId = -1
        pendingProvider = null
        pendingRestoreItem = null
        mainHandler.post { restoreNextWidget() } // lanjut ke widget berikutnya dari restore (jika ada)
    }

    /** Memasang ulang widget hasil restore satu per satu: bind (izin sistem bila perlu) -> konfigurasi -> taruh di posisi semula. */
    private fun restoreNextWidget() {
        if (pendingProvider != null) return // masih ada proses pemasangan widget
        val next = vm.nextWidgetRestore() ?: return
        val info = vm.widgetController.providers().firstOrNull { it.provider.flattenToString() == next.provider }
        if (info == null) {
            vm.emit("Widget ${next.provider.substringAfterLast('.')} tidak tersedia di perangkat ini, dilewati")
            restoreNextWidget()
            return
        }
        pendingRestoreItem = next
        addWidget(info, WidgetTarget.PANEL) // target diabaikan saat pendingRestoreItem terisi
    }

    @Deprecated("Dipakai oleh AppWidgetHost.startAppWidgetConfigureActivityForResult")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != WidgetController.REQUEST_CONFIGURE) return
        val id = data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingWidgetId) ?: pendingWidgetId
        val p = pendingProvider
        if (resultCode == RESULT_OK && p != null) finishWidget(id, p)
        else { vm.widgetController.deleteId(id); clearPending() }
    }
}

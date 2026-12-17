package id.shinlaunch.platform

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Process
import android.os.UserHandle
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Pintasan aplikasi (App Shortcut) yang ditampilkan di menu tekan-lama. */
data class AppShortcut(val id: String, val packageName: String, val label: String)

data class AppInfo(
    val component: String,   // ComponentName.flattenToString()
    val packageName: String,
    val label: String,
    val installTime: Long,
)

class AppRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val user: UserHandle = Process.myUserHandle()
    private val iconCache = LruCache<String, ImageBitmap>(300)
    private var callback: LauncherApps.Callback? = null

    /** Semua aplikasi yang punya activity LAUNCHER, kecuali ShinLaunch sendiri. */
    suspend fun loadApps(): List<AppInfo> = withContext(Dispatchers.IO) {
        launcherApps.getActivityList(null, user)
            .filter { it.componentName.packageName != context.packageName }
            .map {
                AppInfo(
                    component = it.componentName.flattenToString(),
                    packageName = it.componentName.packageName,
                    label = it.label?.toString().orEmpty(),
                    installTime = it.firstInstallTime,
                )
            }
            .sortedBy { it.label.lowercase() }
    }

    suspend fun icon(component: String, sizePx: Int = 144): ImageBitmap? = withContext(Dispatchers.IO) {
        iconCache.get(component)?.let { return@withContext it }
        val cn = ComponentName.unflattenFromString(component) ?: return@withContext null
        val info = launcherApps.getActivityList(cn.packageName, user).firstOrNull { it.componentName == cn }
            ?: return@withContext null
        val bmp = runCatching { info.getBadgedIcon(0).toBitmap(sizePx, sizePx).asImageBitmap() }.getOrNull()
        if (bmp != null) iconCache.put(component, bmp)
        bmp
    }

    fun launch(component: String): Boolean {
        val cn = ComponentName.unflattenFromString(component) ?: return false
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(cn)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    fun openAppInfo(component: String) {
        val cn = ComponentName.unflattenFromString(component) ?: return
        runCatching { launcherApps.startAppDetailsActivity(cn, user, null, null) }
    }

    /** Pintasan statis/dinamis/pin milik aplikasi. Kosong bila ShinLaunch belum menjadi launcher bawaan (izin host) atau gagal. */
    fun shortcutsFor(packageName: String): List<AppShortcut> {
        if (!launcherApps.hasShortcutHostPermission()) return emptyList()
        return runCatching {
            val q = LauncherApps.ShortcutQuery().setPackage(packageName).setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED,
            )
            launcherApps.getShortcuts(q, user).orEmpty()
                .filter { it.isEnabled }
                .sortedBy { it.rank }
                .mapNotNull { sc ->
                    val label = (sc.shortLabel ?: sc.longLabel)?.toString().orEmpty()
                    if (label.isBlank()) null else AppShortcut(sc.id, sc.`package`, label)
                }
                .take(4)
        }.getOrDefault(emptyList())
    }

    fun startShortcut(s: AppShortcut) {
        runCatching { launcherApps.startShortcut(s.packageName, s.id, null, null, user) }
    }

    fun requestUninstall(packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    /** Memanggil [onChanged] saat aplikasi dipasang, dihapus, atau diperbarui. */
    fun startListening(onChanged: () -> Unit) {
        stopListening()
        val cb = object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: UserHandle) { iconCache.evictAll(); onChanged() }
            override fun onPackageAdded(packageName: String, user: UserHandle) = onChanged()
            override fun onPackageChanged(packageName: String, user: UserHandle) { iconCache.evictAll(); onChanged() }
            override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = onChanged()
            override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = onChanged()
        }
        callback = cb
        launcherApps.registerCallback(cb)
    }

    fun stopListening() {
        callback?.let { launcherApps.unregisterCallback(it) }
        callback = null
    }
}

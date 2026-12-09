package id.shinlaunch.platform

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/** Pembungkus API widget resmi (AppWidgetHost). Widget hanya ditampilkan di kartu Widget pada panel. */
class WidgetController(private val context: Context) {
    private val host = AppWidgetHost(context, HOST_ID)
    private val manager: AppWidgetManager = AppWidgetManager.getInstance(context)

    fun startListening() = runCatching { host.startListening() }
    fun stopListening() = runCatching { host.stopListening() }

    fun providers(): List<AppWidgetProviderInfo> =
        manager.installedProviders.sortedBy { it.loadLabel(context.packageManager).lowercase() }

    fun label(info: AppWidgetProviderInfo): String = info.loadLabel(context.packageManager)

    fun allocateId(): Int = host.allocateAppWidgetId()
    fun deleteId(id: Int) = runCatching { host.deleteAppWidgetId(id) }

    fun tryBind(id: Int, provider: ComponentName): Boolean =
        runCatching { manager.bindAppWidgetIdIfAllowed(id, provider) }.getOrDefault(false)

    fun bindPermissionIntent(id: Int, provider: ComponentName): Intent =
        Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)

    fun info(id: Int): AppWidgetProviderInfo? = manager.getAppWidgetInfo(id)

    fun needsConfigure(id: Int): Boolean = info(id)?.configure != null

    fun startConfigure(activity: Activity, id: Int, requestCode: Int) {
        host.startAppWidgetConfigureActivityForResult(activity, id, 0, requestCode, null)
    }

    /** Null bila provider widget sudah dihapus/tidak tersedia lagi. */
    fun createView(ctx: Context, id: Int): AppWidgetHostView? {
        val info = info(id) ?: return null
        return runCatching { host.createView(ctx, id, info) }.getOrNull()
    }

    companion object {
        const val HOST_ID = 0x5348 // "SH"
        const val REQUEST_CONFIGURE = 4711
    }
}

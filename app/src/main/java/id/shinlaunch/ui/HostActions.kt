package id.shinlaunch.ui

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent

/** Tempat widget baru ditaruh. */
enum class WidgetTarget { HOME, PANEL, WEATHER }

/** Aksi yang hanya bisa dilakukan Activity (izin runtime, result launcher, file picker, widget). */
class HostActions(
    val requestCalendarPermission: () -> Unit,
    val requestContactsPermission: () -> Unit,
    val startIntent: (Intent) -> Unit,
    val addWidget: (AppWidgetProviderInfo, WidgetTarget) -> Unit,
    val createWidgetView: (Int) -> AppWidgetHostView?,
    val createBackup: () -> Unit,
    val restoreBackup: () -> Unit,
    val pickWallpaper: () -> Unit,
    val pickAvatar: () -> Unit,
)

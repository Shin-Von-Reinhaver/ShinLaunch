package id.shinlaunch.platform

import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import id.shinlaunch.domain.BadgeMath
import id.shinlaunch.domain.NotifInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Hitungan notifikasi per paket, dibagikan ke UI. Hanya angka; isi notifikasi tidak pernah dibaca. */
object BadgeStore {
    private val _counts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val counts: StateFlow<Map<String, Int>> = _counts
    fun set(m: Map<String, Int>) { _counts.value = m }

    fun isAccessGranted(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
}

/**
 * Notification Listener resmi, dipakai HANYA untuk menghitung jumlah notifikasi aktif per aplikasi (badge).
 * Judul, teks, dan isi notifikasi tidak dibaca, disimpan, atau dikirim ke mana pun.
 */
class NotificationBadgeService : NotificationListenerService() {
    override fun onListenerConnected() = refresh()
    override fun onListenerDisconnected() = BadgeStore.set(emptyMap())
    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()

    private fun refresh() {
        val active = try { activeNotifications } catch (e: SecurityException) { null } ?: return
        val infos = active.map {
            NotifInfo(
                packageName = it.packageName,
                ongoing = it.isOngoing,
                groupSummary = (it.notification.flags and android.app.Notification.FLAG_GROUP_SUMMARY) != 0,
            )
        }
        BadgeStore.set(BadgeMath.compute(infos, ownPackage = packageName))
    }

    companion object {
        /** Dipanggil saat aplikasi dibuka agar layanan tersambung kembali bila proses sempat dimatikan sistem. */
        fun requestRebindIfGranted(context: Context) {
            if (BadgeStore.isAccessGranted(context)) {
                runCatching { requestRebind(ComponentName(context, NotificationBadgeService::class.java)) }
            }
        }
    }
}

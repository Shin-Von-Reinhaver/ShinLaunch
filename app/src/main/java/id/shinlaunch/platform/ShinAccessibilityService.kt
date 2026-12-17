package id.shinlaunch.platform

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent

/**
 * Layanan aksesibilitas MINIMAL: hanya menjalankan tindakan global sistem (buka panel notifikasi, panel pengaturan cepat,
 * kunci layar) yang dipicu gestur pengguna. Tidak mendengarkan event, tidak membaca isi layar
 * (canRetrieveWindowContent=false), dan tidak menyimpan apa pun.
 */
class ShinAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    companion object {
        @Volatile private var instance: ShinAccessibilityService? = null

        fun isConnected(): Boolean = instance != null

        /** Status dari pengaturan sistem (tetap benar walau proses baru dimulai dan layanan belum tersambung). */
        fun isEnabled(context: Context): Boolean {
            val raw = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val me = ComponentName(context, ShinAccessibilityService::class.java)
            return raw.split(':').any { ComponentName.unflattenFromString(it) == me }
        }

        fun openNotifications(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) ?: false
        fun openQuickSettings(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS) ?: false
        fun openRecents(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_RECENTS) ?: false
        fun takeScreenshot(): Boolean =
            Build.VERSION.SDK_INT >= 28 && (instance?.performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT) ?: false)
        fun lockScreen(): Boolean =
            Build.VERSION.SDK_INT >= 28 && (instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) ?: false)
    }
}

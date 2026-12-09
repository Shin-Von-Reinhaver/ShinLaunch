package id.shinlaunch.platform

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/** Device Admin resmi dengan satu kebijakan saja (force-lock) untuk gestur "Kunci layar". */
class LockAdminReceiver : DeviceAdminReceiver()

object LockController {
    private fun admin(context: Context) = ComponentName(context, LockAdminReceiver::class.java)

    fun isEnabled(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return dpm.isAdminActive(admin(context))
    }

    /**
     * Mengunci layar: Device Admin bila aktif, lalu layanan aksesibilitas (Android 9+) bila menyala;
     * jika keduanya belum aktif, membuka layar persetujuan Device Admin. Mengembalikan true bila terkunci.
     */
    fun lockOrRequest(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        if (dpm.isAdminActive(admin(context))) {
            dpm.lockNow()
            return true
        }
        if (ShinAccessibilityService.lockScreen()) return true
        requestAdmin(context)
        return false
    }

    /** Membuka layar persetujuan Device Admin sistem (tanpa mengunci layar). */
    fun requestAdmin(context: Context) {
        context.startActivity(
            Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin(context))
                .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Diperlukan hanya untuk gestur kunci layar. ShinLaunch tidak memakai kebijakan lain.")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Menghapus hak admin (pengguna bisa mencabutnya kapan saja). */
    fun disable(context: Context) {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        runCatching { dpm.removeActiveAdmin(admin(context)) }
    }
}

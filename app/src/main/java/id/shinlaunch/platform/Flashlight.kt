package id.shinlaunch.platform

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager

/** Senter lewat torch mode resmi Android (tanpa izin Kamera). Status disinkronkan lewat TorchCallback. */
object Flashlight {
    @Volatile private var on = false
    private var registered = false

    fun toggle(context: Context): Boolean = try {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        if (!registered) {
            cm.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) { on = enabled }
            }, null)
            registered = true
        }
        val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        if (id == null) false else { cm.setTorchMode(id, !on); true }
    } catch (e: CameraAccessException) {
        false
    } catch (e: IllegalArgumentException) {
        false
    }
}

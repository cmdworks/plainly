package dev.plainly.launcher

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager

/** Toggles the torch. Needs no permission. Watch only while home is on screen. */
class Flashlight(context: Context) : CameraManager.TorchCallback() {
    private val cameras = context.getSystemService(CameraManager::class.java)
    private val id by lazy {
        runCatching {
            cameras.cameraIdList.firstOrNull {
                cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
    }
    private var on = false

    fun start() = cameras.registerTorchCallback(this, null)

    fun stop() = cameras.unregisterTorchCallback(this)

    fun toggle() {
        val camera = id ?: return
        runCatching { cameras.setTorchMode(camera, !on) }
    }

    override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
        if (cameraId == id) on = enabled
    }
}

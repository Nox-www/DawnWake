package com.dawnwake.app.engine

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.util.Log

data class TorchHardwareInfo(
    val cameraId: String?,
    val hasFlash: Boolean,
    val maxStrengthLevel: Int,
    val defaultStrengthLevel: Int,
    val supportsMultiLevel: Boolean
)

/**
 * 硬件手电筒多档亮度控制器（Android 13+ / API 33+ 原生支持）
 * 在 OPPO Find X8 Ultra 上自动探测到 maxStrengthLevel = 4 并精确控制 1~4 档。
 */
class TorchController(context: Context) {

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private var currentLevel: Int = 0

    val hardwareInfo: TorchHardwareInfo by lazy { detectHardware() }

    private fun detectHardware(): TorchHardwareInfo {
        return try {
            for (id in cameraManager.cameraIdList) {
                val chars = cameraManager.getCameraCharacteristics(id)
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                if (facing == CameraCharacteristics.LENS_FACING_BACK && hasFlash) {
                    val maxLevel = chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
                    val defaultLevel = chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_DEFAULT_LEVEL) ?: 1
                    return TorchHardwareInfo(
                        cameraId = id,
                        hasFlash = true,
                        maxStrengthLevel = maxLevel.coerceAtLeast(1),
                        defaultStrengthLevel = defaultLevel.coerceIn(1, maxLevel.coerceAtLeast(1)),
                        supportsMultiLevel = maxLevel > 1
                    )
                }
            }
            TorchHardwareInfo(null, false, 1, 1, false)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to inspect camera torch capabilities", e)
            TorchHardwareInfo(null, false, 1, 1, false)
        }
    }

    /**
     * 设置手电筒亮度档位：0 = 关闭，1..maxStrengthLevel = 开启对应物理档位
     */
    fun setTorchLevel(level: Int): Boolean {
        val info = hardwareInfo
        val camId = info.cameraId ?: return false
        val clamped = level.coerceIn(0, info.maxStrengthLevel)

        return try {
            if (clamped == 0) {
                cameraManager.setTorchMode(camId, false)
                currentLevel = 0
                true
            } else if (info.supportsMultiLevel) {
                cameraManager.turnOnTorchWithStrengthLevel(camId, clamped)
                currentLevel = clamped
                true
            } else {
                cameraManager.setTorchMode(camId, true)
                currentLevel = 1
                true
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to set torch level=$clamped", e)
            false
        }
    }

    fun turnOff() {
        setTorchLevel(0)
    }

    fun getCurrentLevel(): Int = currentLevel

    companion object {
        private const val TAG = "TorchController"
    }
}

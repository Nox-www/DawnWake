package com.dawnwake.app.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class HeadphoneStatus(
    val isConnected: Boolean = false,
    val deviceName: String? = null,
    val connectionType: String = "未连接耳机（保持绝对静音）"
)

/**
 * 耳机音频路由守卫
 *
 * 严格检测蓝牙耳机（A2DP / LE Audio / SCO）与有线耳机（3.5mm / USB-C）。
 * 只要未检测到耳机，拒绝一切音频输出，彻底杜绝手机扬声器外放。
 */
class HeadphoneRouteGuard(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val _status = MutableStateFlow(inspectCurrentStatus())
    val status: StateFlow<HeadphoneStatus> = _status.asStateFlow()

    private var onBecomingNoisyCallback: (() -> Unit)? = null
    private var isRegistered = false

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refresh()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            val updated = refresh()
            if (!updated.isConnected) {
                onBecomingNoisyCallback?.invoke()
            }
        }
    }

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                refresh()
                onBecomingNoisyCallback?.invoke()
            }
        }
    }

    fun startMonitoring(onHeadphoneLost: (() -> Unit)? = null) {
        onBecomingNoisyCallback = onHeadphoneLost
        refresh()
        if (!isRegistered) {
            audioManager.registerAudioDeviceCallback(deviceCallback, null)
            context.registerReceiver(
                noisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            )
            isRegistered = true
        }
    }

    fun stopMonitoring() {
        if (isRegistered) {
            runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
            runCatching { context.unregisterReceiver(noisyReceiver) }
            isRegistered = false
        }
        onBecomingNoisyCallback = null
    }

    fun refresh(): HeadphoneStatus {
        val current = inspectCurrentStatus()
        _status.value = current
        return current
    }

    fun isConnectedNow(): Boolean = inspectCurrentStatus().isConnected

    private fun inspectCurrentStatus(): HeadphoneStatus {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val matched = outputs.firstOrNull { device ->
            device.type in ALLOWED_HEADPHONE_TYPES
        }
        if (matched == null) {
            return HeadphoneStatus(
                isConnected = false,
                deviceName = null,
                connectionType = "未连接耳机（响铃已自动静音）"
            )
        }
        val typeLabel = when (matched.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "蓝牙耳机"
            AudioDeviceInfo.TYPE_BLE_HEADSET -> "低功耗蓝牙耳机"
            AudioDeviceInfo.TYPE_USB_HEADSET -> "USB-C 有线耳机"
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "有线耳机"
            else -> "耳机设备"
        }
        val name = matched.productName?.toString()?.takeIf { it.isNotBlank() } ?: typeLabel
        return HeadphoneStatus(
            isConnected = true,
            deviceName = name,
            connectionType = "$typeLabel · 仅媒体通道播放"
        )
    }

    companion object {
        private val ALLOWED_HEADPHONE_TYPES = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET
        )
    }
}

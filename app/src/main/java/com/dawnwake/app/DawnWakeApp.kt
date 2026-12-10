package com.dawnwake.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.net.Uri

class DawnWakeApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // 清理旧版静默全屏通道，强制系统按新版非静默闹钟通道策略点亮屏幕
        runCatching { manager.deleteNotificationChannel("dawn_alarm_fullscreen_v2") }

        // 光唤醒前台保活通道（静默，不发声不震动，避免打扰入睡或提前惊醒）
        val lightChannel = NotificationChannel(
            CHANNEL_LIGHT_WAKE,
            "晨曦光唤醒进程",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "在闹钟前执行屏幕或手电筒渐亮光唤醒时的前台守护通知"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }

        // 关键：ColorOS 15~17 会把 setSound(null, null) 判定为「静默通知」从而禁止息屏亮屏！
        // 绑定 50ms 绝对零分贝静音 WAV（USAGE_ALARM），既保证 0 声音外放，又让系统按正式闹钟强制亮屏并弹出 FullScreenIntent！
        val silentAlarmUri = Uri.parse("android.resource://$packageName/${R.raw.silent_channel_trigger}")
        val alarmAudioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val alarmChannel = NotificationChannel(
            CHANNEL_ALARM_FULLSCREEN,
            "微光锁屏全屏日出唤醒",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "在息屏与后台状态下准时点亮屏幕并拉起全屏日出画布（0 分贝静音触发）"
            setSound(silentAlarmUri, alarmAudioAttrs)
            enableVibration(false)
            setBypassDnd(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }

        manager.createNotificationChannel(lightChannel)
        manager.createNotificationChannel(alarmChannel)
    }

    companion object {
        const val CHANNEL_LIGHT_WAKE = "dawn_light_wake_channel"
        const val CHANNEL_ALARM_FULLSCREEN = "dawn_alarm_fullscreen_v3"
    }
}

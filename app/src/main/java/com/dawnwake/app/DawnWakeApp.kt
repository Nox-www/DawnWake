package com.dawnwake.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build

class DawnWakeApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // 光唤醒前台保活通道（静默，不发声不震动，避免打扰入睡或提前惊醒）
        val lightChannel = NotificationChannel(
            CHANNEL_LIGHT_WAKE,
            "晨曦光唤醒进程",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "在闹钟前执行手电筒渐亮光唤醒时的前台守护通知"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }

        // 闹钟到达锁屏全屏提醒通道（升级 v2 通道并开启绕过勿扰，确保 ColorOS 15 后台息屏必弹全屏）
        val alarmChannel = NotificationChannel(
            CHANNEL_ALARM_FULLSCREEN,
            "微光锁屏全屏日出唤醒",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "在息屏与后台状态下准时点亮屏幕并拉起全屏日出画布"
            setSound(null, null)
            enableVibration(false)
            setBypassDnd(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }

        manager.createNotificationChannel(lightChannel)
        manager.createNotificationChannel(alarmChannel)
    }

    companion object {
        const val CHANNEL_LIGHT_WAKE = "dawn_light_wake_channel"
        const val CHANNEL_ALARM_FULLSCREEN = "dawn_alarm_fullscreen_v2"
    }
}

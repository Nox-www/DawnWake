package com.dawnwake.app.system

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.dawnwake.app.DawnWakeApp
import com.dawnwake.app.service.WakeGuardAccessibilityService

data class GuardCheckItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val isGranted: Boolean,
    val isRequired: Boolean,
    val actionLabel: String
)

data class GuardSnapshot(
    val items: List<GuardCheckItem>,
    val isColorOsFamily: Boolean,
    val deviceDisplayName: String
) {
    val requiredCount: Int get() = items.count { it.isRequired }
    val requiredGrantedCount: Int get() = items.count { it.isRequired && it.isGranted }
    val allRequiredReady: Boolean get() = requiredGrantedCount == requiredCount
}

/**
 * 次日必响权限与 OPPO ColorOS 专项保活体检助手
 */
object PermissionGuardHelper {

    fun isColorOsFamily(): Boolean {
        val brand = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        return brand.contains("oppo") || brand.contains("oneplus") || brand.contains("realme")
    }

    fun inspect(context: Context): GuardSnapshot {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val exactAlarmOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else true

        val batteryUnrestricted = powerManager.isIgnoringBatteryOptimizations(context.packageName)

        val notifOk = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED

        val importance = notificationManager.getNotificationChannel(DawnWakeApp.CHANNEL_ALARM_FULLSCREEN)
            ?.importance ?: NotificationManager.IMPORTANCE_NONE
        val channelOk = importance >= NotificationManager.IMPORTANCE_HIGH
        val fullScreenOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            notificationManager.canUseFullScreenIntent()
        } else true

        val overlayOk = Settings.canDrawOverlays(context)

        val bluetoothOk = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED

        val accessibilityOk = isAccessibilityServiceEnabled(context)

        val items = listOf(
            GuardCheckItem(
                id = "exact_alarm",
                title = "精确闹钟调度",
                subtitle = "保证提前 30 分钟准时穿透休眠点亮手电筒",
                isGranted = exactAlarmOk,
                isRequired = true,
                actionLabel = "去授权"
            ),
            GuardCheckItem(
                id = "battery_opt",
                title = "忽略电池优化（后台不受限）",
                subtitle = "防止手机锁屏入睡数小时后系统冻结调光进程",
                isGranted = batteryUnrestricted,
                isRequired = true,
                actionLabel = "设为不受限"
            ),
            GuardCheckItem(
                id = "notifications",
                title = "通知与前台守护",
                subtitle = "显示光唤醒实时档位与一键关闭按钮（已静音）",
                isGranted = notifOk,
                isRequired = true,
                actionLabel = "允许通知"
            ),
            GuardCheckItem(
                id = "overlay",
                title = "悬浮窗 / 后台弹出界面（息屏必开）",
                subtitle = "Android 15 与 ColorOS 15 切后台后息屏拉起全屏日出必需",
                isGranted = overlayOk,
                isRequired = true,
                actionLabel = "去开启"
            ),
            GuardCheckItem(
                id = "alarm_channel",
                title = "闹钟通知通道",
                subtitle = if (channelOk) "已允许高优先级通知" else "请允许闹钟通知并开启横幅，优先级过低可能只显示卡片",
                isGranted = channelOk,
                isRequired = true,
                actionLabel = "去设置"
            ),
            GuardCheckItem(
                id = "fullscreen_intent",
                title = "锁屏全屏唤醒界面",
                subtitle = "早上到达闹钟时刻自动点亮全屏日出画布",
                isGranted = fullScreenOk,
                isRequired = true,
                actionLabel = "去开启"
            ),
            GuardCheckItem(
                id = "bluetooth",
                title = "蓝牙耳机路由检测",
                subtitle = "识别蓝牙耳机名称与状态，无耳机时严格静音绝不外放",
                isGranted = bluetoothOk,
                isRequired = true,
                actionLabel = "允许检测"
            ),
            GuardCheckItem(
                id = "accessibility",
                title = "无障碍防冻结守护（可选加强）",
                subtitle = "不读取任何屏幕内容；如仍偶发被系统清理可开启",
                isGranted = accessibilityOk,
                isRequired = false,
                actionLabel = "前往无障碍"
            )
        )

        return GuardSnapshot(
            items = items,
            isColorOsFamily = isColorOsFamily(),
            deviceDisplayName = "${Build.MANUFACTURER} ${Build.MODEL}"
        )
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val expected = ComponentName(context, WakeGuardAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    fun openExactAlarmSettings(context: Context) {
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.parse("package:${context.packageName}")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startSafely(context, intent)
    }

    fun openIgnoreBatteryOptimization(context: Context) {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        if (!startSafely(context, intent)) {
            openAppDetails(context)
        }
    }

    fun openOverlaySettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        if (!startSafely(context, intent)) {
            openAppDetails(context)
        }
    }

    fun openAlarmChannelSettings(context: Context) {
        val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            putExtra(Settings.EXTRA_CHANNEL_ID, DawnWakeApp.CHANNEL_ALARM_FULLSCREEN)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        if (!startSafely(context, intent)) openAppDetails(context)
    }

    fun openFullScreenIntentSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${context.packageName}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            if (startSafely(context, intent)) return
        }
        openAppDetails(context)
    }

    fun openAccessibilitySettings(context: Context) {
        startSafely(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        })
    }

    /**
     * 尝试直接跳转到 OPPO ColorOS 自启动管理 / 耗电管理页，失败则回落至应用详情页。
     */
    fun openColorOsAutoStart(context: Context) {
        val candidates = listOf(
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
            ComponentName("com.oplus.battery", "com.oplus.powermanager.fuelgaue.PowerUsageModelActivity")
        )
        for (cn in candidates) {
            val intent = Intent().apply {
                component = cn
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            if (startSafely(context, intent)) return
        }
        openAppDetails(context)
    }

    fun openAppDetails(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startSafely(context, intent)
    }

    private fun startSafely(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}

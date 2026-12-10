package com.dawnwake.app.scheduler

import android.app.ActivityOptions
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.dawnwake.app.MainActivity
import com.dawnwake.app.data.LightSourceMode
import com.dawnwake.app.data.WakeAlarmConfig
import com.dawnwake.app.receiver.AlarmTriggerReceiver
import com.dawnwake.app.ui.wake.WakeAlarmActivity
import java.time.DayOfWeek
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

data class ScheduledTimes(
    val lightStartMillis: Long,
    val targetAlarmMillis: Long
)

/**
 * 精准闹钟调度器（v2.0.0 双通道锁屏直拉架构）
 *
 * 针对 Android 14~17 / ColorOS 17 后台息屏拦截：
 * 1. 屏幕日出模式下，AlarmManager.setAlarmClock 的主 PendingIntent 直接采用系统特权级
 *    PendingIntent.getActivity -> WakeAlarmActivity（由 system_server 直接点亮锁屏拉起界面，天然豁免后台限制）。
 * 2. 同时在 +1.2 秒注册 setExactAndAllowWhileIdle 广播兜底启动 WakeForegroundService（幂等去重 + 悬浮窗兜底）。
 */
class AlarmScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun canScheduleExact(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun schedule(config: WakeAlarmConfig): ScheduledTimes? {
        cancel(config.id)
        if (!config.enabled) return null

        val times = computeNextTriggerTimes(config, ZonedDateTime.now()) ?: return null

        val showIntent = PendingIntent.getActivity(
            context,
            REQ_SHOW_APP,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val lightReceiverPending = createReceiverPendingIntent(
            requestCode = REQ_LIGHT_START + config.id,
            action = AlarmTriggerReceiver.ACTION_START_LIGHT_WAKE,
            targetAlarmMillis = times.targetAlarmMillis,
            lightStartMillis = times.lightStartMillis
        )

        val backupPending = createReceiverPendingIntent(
            requestCode = REQ_ALARM_BACKUP + config.id,
            action = AlarmTriggerReceiver.ACTION_TRIGGER_ALARM_BACKUP,
            targetAlarmMillis = times.targetAlarmMillis,
            lightStartMillis = times.lightStartMillis
        )

        try {
            if (config.lightSourceMode == LightSourceMode.SCREEN_SUNRISE) {
                // 主触发：由 system_server 的 setAlarmClock 直接启动锁屏全屏 WakeAlarmActivity
                val directActivityPending = createWakeActivityPendingIntent(
                    requestCode = REQ_DIRECT_WAKE_ACTIVITY + config.id,
                    isDemo = false,
                    lightStartMillis = times.lightStartMillis,
                    targetAlarmMillis = times.targetAlarmMillis
                )
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(times.lightStartMillis, showIntent),
                    directActivityPending
                )
                // +1.2 秒服务广播双保险兜底
                scheduleExactWakeup(times.lightStartMillis + 1_200L, lightReceiverPending)
            } else {
                // 手电筒模式：启光阶段保持息屏，仅启动前台调光服务
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(times.lightStartMillis, showIntent),
                    lightReceiverPending
                )
            }

            // 正点峰值兜底触发
            scheduleExactWakeup(times.targetAlarmMillis, backupPending)

            Log.i(TAG, "v2 Scheduled lightStart=${times.lightStartMillis}, targetAlarm=${times.targetAlarmMillis}")
        } catch (e: SecurityException) {
            Log.e(TAG, "Exact alarm permission denied", e)
            return null
        }

        return times
    }

    /**
     * 10 秒后台 + 息屏点亮真机自测（与真实早间闹钟采用 100% 相同的 setAlarmClock 直拉 + 服务兜底链路）
     */
    fun scheduleLockscreenWakeTest(delaySeconds: Int = 10): Boolean {
        val triggerAt = System.currentTimeMillis() + delaySeconds * 1000L
        val targetAt = triggerAt + 15_000L

        val showIntent = PendingIntent.getActivity(
            context,
            REQ_SHOW_APP,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val directDemoActivity = createWakeActivityPendingIntent(
            requestCode = REQ_LOCKSCREEN_TEST_ACTIVITY,
            isDemo = true,
            lightStartMillis = triggerAt,
            targetAlarmMillis = targetAt
        )

        val demoReceiverBackup = createReceiverPendingIntent(
            requestCode = REQ_LOCKSCREEN_TEST_RECEIVER,
            action = AlarmTriggerReceiver.ACTION_LOCKSCREEN_DEMO,
            targetAlarmMillis = targetAt,
            lightStartMillis = triggerAt
        )

        return try {
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(triggerAt, showIntent),
                directDemoActivity
            )
            scheduleExactWakeup(triggerAt + 1_200L, demoReceiverBackup)
            true
        } catch (e: SecurityException) {
            Log.e(TAG, "Exact alarm permission denied for lockscreen test", e)
            false
        }
    }

    fun cancel(alarmId: Int = 1) {
        val directActivity = createWakeActivityPendingIntent(
            requestCode = REQ_DIRECT_WAKE_ACTIVITY + alarmId,
            isDemo = false,
            lightStartMillis = 0L,
            targetAlarmMillis = 0L
        )
        val lightPending = createReceiverPendingIntent(
            requestCode = REQ_LIGHT_START + alarmId,
            action = AlarmTriggerReceiver.ACTION_START_LIGHT_WAKE,
            targetAlarmMillis = 0L,
            lightStartMillis = 0L
        )
        val backupPending = createReceiverPendingIntent(
            requestCode = REQ_ALARM_BACKUP + alarmId,
            action = AlarmTriggerReceiver.ACTION_TRIGGER_ALARM_BACKUP,
            targetAlarmMillis = 0L,
            lightStartMillis = 0L
        )
        alarmManager.cancel(directActivity)
        alarmManager.cancel(lightPending)
        alarmManager.cancel(backupPending)
    }

    private fun scheduleExactWakeup(triggerAtMillis: Long, pendingIntent: PendingIntent) {
        if (canScheduleExact()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        }
    }

    private fun createWakeActivityPendingIntent(
        requestCode: Int,
        isDemo: Boolean,
        lightStartMillis: Long,
        targetAlarmMillis: Long
    ): PendingIntent {
        val intent = Intent(context, WakeAlarmActivity::class.java).apply {
            action = WakeAlarmActivity.ACTION_ALARM_CLOCK_DIRECT_LAUNCH
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_NO_USER_ACTION
            putExtra(WakeAlarmActivity.EXTRA_FROM_ALARM_CLOCK, true)
            putExtra(WakeAlarmActivity.EXTRA_IS_DEMO, isDemo)
            putExtra(AlarmTriggerReceiver.EXTRA_LIGHT_START_MILLIS, lightStartMillis)
            putExtra(AlarmTriggerReceiver.EXTRA_TARGET_ALARM_MILLIS, targetAlarmMillis)
        }

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val opts = ActivityOptions.makeBasic()
                .setPendingIntentCreatorBackgroundActivityStartMode(
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                )
            PendingIntent.getActivity(context, requestCode, intent, flags, opts.toBundle())
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            val opts = ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                )
            PendingIntent.getActivity(context, requestCode, intent, flags, opts.toBundle())
        } else {
            PendingIntent.getActivity(context, requestCode, intent, flags)
        }
    }

    private fun createReceiverPendingIntent(
        requestCode: Int,
        action: String,
        targetAlarmMillis: Long,
        lightStartMillis: Long
    ): PendingIntent {
        val intent = Intent(context, AlarmTriggerReceiver::class.java).apply {
            this.action = action
            putExtra(AlarmTriggerReceiver.EXTRA_TARGET_ALARM_MILLIS, targetAlarmMillis)
            putExtra(AlarmTriggerReceiver.EXTRA_LIGHT_START_MILLIS, lightStartMillis)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val TAG = "AlarmScheduler"
        private const val REQ_SHOW_APP = 100
        private const val REQ_LIGHT_START = 1000
        private const val REQ_ALARM_BACKUP = 2000
        private const val REQ_LOCKSCREEN_TEST_RECEIVER = 3000
        private const val REQ_LOCKSCREEN_TEST_ACTIVITY = 3100
        private const val REQ_DIRECT_WAKE_ACTIVITY = 4000

        fun computeNextTriggerTimes(
            config: WakeAlarmConfig,
            now: ZonedDateTime
        ): ScheduledTimes? {
            val baseToday = now.withHour(config.hour)
                .withMinute(config.minute)
                .withSecond(0)
                .withNano(0)

            for (dayOffset in 0..7) {
                val candidateTarget = baseToday.plusDays(dayOffset.toLong())
                if (!candidateTarget.isAfter(now.plusSeconds(10))) continue

                val isoDay = candidateTarget.dayOfWeek.value
                if (config.repeatDays.isNotEmpty() && isoDay !in config.repeatDays) {
                    continue
                }

                val idealLightStart = candidateTarget.minus(config.lightDurationMinutes.toLong(), ChronoUnit.MINUTES)
                val actualLightStart = if (idealLightStart.isBefore(now.plusSeconds(3))) {
                    now.plusSeconds(3)
                } else {
                    idealLightStart
                }

                return ScheduledTimes(
                    lightStartMillis = actualLightStart.toInstant().toEpochMilli(),
                    targetAlarmMillis = candidateTarget.toInstant().toEpochMilli()
                )
            }
            return null
        }

        fun formatRepeatDays(repeatDays: Set<Int>): String {
            return when {
                repeatDays.isEmpty() -> "仅一次"
                repeatDays.size == 7 -> "每天"
                repeatDays == setOf(1, 2, 3, 4, 5) -> "工作日"
                repeatDays == setOf(6, 7) -> "周末"
                else -> repeatDays.sorted().joinToString(" ") { day ->
                    when (DayOfWeek.of(day)) {
                        DayOfWeek.MONDAY -> "周一"
                        DayOfWeek.TUESDAY -> "周二"
                        DayOfWeek.WEDNESDAY -> "周三"
                        DayOfWeek.THURSDAY -> "周四"
                        DayOfWeek.FRIDAY -> "周五"
                        DayOfWeek.SATURDAY -> "周六"
                        DayOfWeek.SUNDAY -> "周日"
                    }
                }
            }
        }
    }
}

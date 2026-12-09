package com.dawnwake.app.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.dawnwake.app.MainActivity
import com.dawnwake.app.data.WakeAlarmConfig
import com.dawnwake.app.receiver.AlarmTriggerReceiver
import java.time.DayOfWeek
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

data class ScheduledTimes(
    val lightStartMillis: Long,
    val targetAlarmMillis: Long
)

/**
 * 精准闹钟调度器
 *
 * 使用 AlarmManager.setAlarmClock() —— Android 最高优先级唤醒接口，
 * 可穿透 Doze 深度休眠模式并在 ColorOS 等国产 ROM 中获得系统级豁免。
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

        // 1. 主触发：在闹钟前 N 分钟启动光唤醒曲线
        val lightPending = createReceiverPendingIntent(
            requestCode = REQ_LIGHT_START + config.id,
            action = AlarmTriggerReceiver.ACTION_START_LIGHT_WAKE,
            targetAlarmMillis = times.targetAlarmMillis,
            lightStartMillis = times.lightStartMillis
        )

        // 2. 兜底触发：在闹钟正点（如 07:00）确保响铃与极微震动必达
        val backupPending = createReceiverPendingIntent(
            requestCode = REQ_ALARM_BACKUP + config.id,
            action = AlarmTriggerReceiver.ACTION_TRIGGER_ALARM_BACKUP,
            targetAlarmMillis = times.targetAlarmMillis,
            lightStartMillis = times.lightStartMillis
        )

        try {
            val lightInfo = AlarmManager.AlarmClockInfo(times.lightStartMillis, showIntent)
            alarmManager.setAlarmClock(lightInfo, lightPending)

            if (canScheduleExact()) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    times.targetAlarmMillis,
                    backupPending
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    times.targetAlarmMillis,
                    backupPending
                )
            }
            Log.i(TAG, "Scheduled lightStart=${times.lightStartMillis}, targetAlarm=${times.targetAlarmMillis}")
        } catch (e: SecurityException) {
            Log.e(TAG, "Exact alarm permission denied", e)
            return null
        }

        return times
    }

    /**
     * 10 秒息屏点亮真机自测：通过真实 setAlarmClock 在 10 秒后触发日出演示，
     * 用户点击后立刻按电源键息屏，即可现场验证明早能否自动亮屏。
     */
    fun scheduleLockscreenWakeTest(delaySeconds: Int = 10): Boolean {
        val triggerAt = System.currentTimeMillis() + delaySeconds * 1000L
        val showIntent = PendingIntent.getActivity(
            context,
            REQ_SHOW_APP,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val demoPending = createReceiverPendingIntent(
            requestCode = REQ_LOCKSCREEN_TEST,
            action = AlarmTriggerReceiver.ACTION_LOCKSCREEN_DEMO,
            targetAlarmMillis = triggerAt + 15_000L,
            lightStartMillis = triggerAt
        )
        return try {
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showIntent), demoPending)
            true
        } catch (e: SecurityException) {
            Log.e(TAG, "Exact alarm permission denied for lockscreen test", e)
            false
        }
    }

    fun cancel(alarmId: Int = 1) {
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
        alarmManager.cancel(lightPending)
        alarmManager.cancel(backupPending)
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
        private const val REQ_LOCKSCREEN_TEST = 3000

        /**
         * 计算下一次闹钟正点时间与启光时间。
         * 如果当前已进入启光窗口但尚未到闹钟正点，则立即（5秒后）启光并按剩余比例平滑追赶。
         */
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

                val isoDay = candidateTarget.dayOfWeek.value // 1=Mon..7=Sun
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

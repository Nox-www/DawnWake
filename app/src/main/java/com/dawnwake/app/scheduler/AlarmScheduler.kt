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

/** 主闹钟通过广播启动服务，屏幕模式另有一次延迟的页面启动。 */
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

        // Protect the actual user-selected deadline first. Idle alarms can be batched
        // or reordered by Android, especially when the sunrise starts close to the deadline.
        try {
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(times.targetAlarmMillis, showIntent),
                backupPending
            )
        } catch (e: SecurityException) {
            Log.e(TAG, "Exact alarm permission denied for ringing deadline", e)
            return null
        }

        if (times.lightStartMillis < times.targetAlarmMillis) {
            try {
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(times.lightStartMillis, showIntent),
                    lightReceiverPending
                )
            } catch (e: SecurityException) {
                Log.w(TAG, "Could not schedule sunrise; keeping ringing deadline", e)
            }
        }

        if (config.lightSourceMode == LightSourceMode.SCREEN_SUNRISE &&
            times.lightStartMillis + 1_200L < times.targetAlarmMillis) {
            try {
                val directActivityPending = createWakeActivityPendingIntent(
                    requestCode = REQ_DIRECT_WAKE_ACTIVITY + config.id,
                    isDemo = false,
                    lightStartMillis = times.lightStartMillis,
                    targetAlarmMillis = times.targetAlarmMillis
                )
                scheduleExactWakeup(times.lightStartMillis + 1_200L, directActivityPending)
            } catch (e: SecurityException) {
                Log.w(TAG, "Could not schedule optional direct activity launch", e)
            }
        }

        Log.i(TAG, "Scheduled lightStart=${times.lightStartMillis}, targetAlarm=${times.targetAlarmMillis}")

        return times
    }

    /** 熄屏自测复用正式闹钟的广播和延迟页面启动。 */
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
                demoReceiverBackup
            )
            scheduleExactWakeup(triggerAt + 1_200L, directDemoActivity)
            true
        } catch (e: SecurityException) {
            Log.e(TAG, "Exact alarm permission denied for lockscreen test", e)
            false
        }
    }

    fun cancelDelayedLaunch(isDemo: Boolean, alarmId: Int = 1) {
        val request = if (isDemo) REQ_LOCKSCREEN_TEST_ACTIVITY else REQ_DIRECT_WAKE_ACTIVITY + alarmId
        val intent = Intent(context, WakeAlarmActivity::class.java).apply {
            action = WakeAlarmActivity.ACTION_ALARM_CLOCK_DIRECT_LAUNCH
        }
        val pending = PendingIntent.getActivity(
            context, request, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        alarmManager.cancel(pending)
    }

    fun cancelRingingDeadline(alarmId: Int = 1) {
        val intent = Intent(context, AlarmTriggerReceiver::class.java).apply {
            action = AlarmTriggerReceiver.ACTION_TRIGGER_ALARM_BACKUP
        }
        val pending = PendingIntent.getBroadcast(
            context, REQ_ALARM_BACKUP + alarmId, intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        alarmManager.cancel(pending)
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching {
                val opts = ActivityOptions.makeBasic()
                    .setPendingIntentCreatorBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                return PendingIntent.getActivity(context, requestCode, intent, flags, opts.toBundle())
            }
        }
        return PendingIntent.getActivity(context, requestCode, intent, flags)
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
                if (!candidateTarget.isAfter(now)) continue

                val isoDay = candidateTarget.dayOfWeek.value
                if (config.repeatDays.isNotEmpty() && isoDay !in config.repeatDays) {
                    continue
                }

                val idealLightStart = candidateTarget.minus(config.lightDurationMinutes.toLong(), ChronoUnit.MINUTES)
                val actualLightStart = if (idealLightStart.isBefore(now.plusSeconds(3))) {
                    minOf(now.plusSeconds(3), candidateTarget)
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

        fun needsReschedule(before: WakeAlarmConfig, after: WakeAlarmConfig): Boolean =
            before.enabled != after.enabled || (after.enabled && (
                before.hour != after.hour || before.minute != after.minute ||
                    before.repeatDays != after.repeatDays || before.lightDurationMinutes != after.lightDurationMinutes ||
                    before.lightSourceMode != after.lightSourceMode))

        fun planLabel(config: WakeAlarmConfig, now: ZonedDateTime): String {
            if (!config.enabled) return "闹钟已关闭 · 点击下方开关启用"
            val times = computeNextTriggerTimes(config, now) ?: return "请检查重复日期"
            fun stamp(millis: Long): String {
                val time = java.time.Instant.ofEpochMilli(millis).atZone(now.zone)
                val day = when (time.toLocalDate()) {
                    now.toLocalDate() -> "今天"
                    now.toLocalDate().plusDays(1) -> "明天"
                    else -> "周${"一二三四五六日"[time.dayOfWeek.value - 1]}"
                }
                return "$day %02d:%02d".format(time.hour, time.minute)
            }
            val light = if (times.lightStartMillis == times.targetAlarmMillis) "直接唤醒"
                else "${stamp(times.lightStartMillis)} 起亮"
            return "${stamp(times.targetAlarmMillis)} 响铃 · $light"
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

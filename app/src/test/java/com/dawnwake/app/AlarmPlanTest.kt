package com.dawnwake.app

import com.dawnwake.app.data.WakeAlarmConfig
import com.dawnwake.app.scheduler.AlarmScheduler
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZonedDateTime

class AlarmPlanTest {
    private val now = ZonedDateTime.parse("2026-12-14T06:59:53+08:00")
    private val alarm = WakeAlarmConfig(enabled = true, hour = 7, minute = 0)

    @Test fun nearDeadline_doesNotSkipTodaysAlarm() {
        val times = requireNotNull(AlarmScheduler.computeNextTriggerTimes(alarm, now))
        assertEquals(now.plusSeconds(7).toInstant().toEpochMilli(), times.targetAlarmMillis)
        assertEquals(now.plusSeconds(3).toInstant().toEpochMilli(), times.lightStartMillis)
    }

    @Test fun lastSecond_lightDoesNotStartAfterTarget() {
        val times = requireNotNull(AlarmScheduler.computeNextTriggerTimes(alarm, now.plusSeconds(6)))
        assertEquals(now.plusSeconds(7).toInstant().toEpochMilli(), times.targetAlarmMillis)
        assertEquals(times.targetAlarmMillis, times.lightStartMillis)
    }

    @Test fun fridayNight_showsNextWorkday() {
        val friday = ZonedDateTime.parse("2026-12-18T21:10:00+08:00")
        assertEquals("周一 07:00 响铃 · 周一 06:30 起亮", AlarmScheduler.planLabel(alarm, friday))
    }

    @Test fun overnightPlan_distinguishesDates() {
        val late = ZonedDateTime.parse("2026-12-14T23:00:00+08:00")
        assertEquals("明天 00:10 响铃 · 今天 23:40 起亮", AlarmScheduler.planLabel(
            alarm.copy(hour = 0, minute = 10, repeatDays = emptySet()), late))
    }

    @Test fun soundAndVibrationChanges_keepTheRegisteredAlarm() {
        assertEquals(false, AlarmScheduler.needsReschedule(alarm, alarm.copy(vibrationAmplitude = 55, headphoneAudioEnabled = false)))
        assertEquals(true, AlarmScheduler.needsReschedule(alarm, alarm.copy(enabled = false)))
        assertEquals(true, AlarmScheduler.needsReschedule(alarm, alarm.copy(repeatDays = emptySet())))
        assertEquals(true, AlarmScheduler.needsReschedule(alarm, alarm.copy(lightDurationMinutes = 15)))
    }
}

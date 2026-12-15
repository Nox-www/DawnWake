package com.dawnwake.app

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.os.PowerManager
import android.view.WindowManager
import androidx.test.core.app.ApplicationProvider
import com.dawnwake.app.data.WakeAlarmConfig
import com.dawnwake.app.data.WakePhase
import com.dawnwake.app.receiver.AlarmTriggerReceiver
import com.dawnwake.app.scheduler.AlarmScheduler
import com.dawnwake.app.service.WakeForegroundService
import com.dawnwake.app.ui.wake.SunrisePaletteMath
import com.dawnwake.app.ui.wake.WakeAlarmActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowPowerManager
import org.robolectric.shadows.ShadowSettings

/**
 * 针对「App 切后台 + 手机息屏」场景的全链路自动化回归测试（v2.0.0）
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = DawnWakeApp::class)
class BackgroundScreenOffWakeTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        WakeForegroundService.resetStateForTesting()
        WakeAlarmActivity.isCurrentlyVisible = false
    }

    @After
    fun tearDown() {
        WakeForegroundService.resetStateForTesting()
        WakeAlarmActivity.isCurrentlyVisible = false
    }

    @Test
    fun scheduleLockscreenWakeTest_registersDirectAlarmClockAndBackupAlarm() {
        val alarmManager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAm = shadowOf(alarmManager)
        shadowAm.javaClass.methods
            .firstOrNull { it.name == "setCanScheduleExactAlarms" && it.parameterCount == 1 }
            ?.let { m ->
                if (java.lang.reflect.Modifier.isStatic(m.modifiers)) {
                    m.invoke(null, true)
                } else {
                    m.invoke(shadowAm, true)
                }
            }

        val scheduler = AlarmScheduler(app)
        val ok = scheduler.scheduleLockscreenWakeTest(delaySeconds = 10)
        assertTrue("scheduleLockscreenWakeTest should succeed", ok)

        // 验证同时注册了：1) setAlarmClock 主特权闹钟  2) +1.2s 广播兜底精确闹钟
        val scheduled = shadowAm.scheduledAlarms
        assertTrue(
            "Expected at least 2 scheduled alarms (direct AlarmClock + 1.2s backup), got ${scheduled.size}",
            scheduled.size >= 2
        )
        val hasAlarmClock = scheduled.any { it.alarmClockInfo != null }
        assertTrue("Must register a privileged AlarmClockInfo entry", hasAlarmClock)
    }

    @Test
    fun regularAlarm_registersRingingDeadlineAndSunriseAsAlarmClockEntries() {
        val alarmManager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAm = shadowOf(alarmManager)
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val future = java.time.ZonedDateTime.now().plusHours(1)
        val config = WakeAlarmConfig(enabled = true, hour = future.hour, minute = future.minute,
            repeatDays = emptySet(), lightDurationMinutes = 15)
        val scheduler = AlarmScheduler(app)
        val times = requireNotNull(scheduler.schedule(config))

        val alarmClockTimes = shadowAm.scheduledAlarms.mapNotNull { it.alarmClockInfo?.triggerTime }.toSet()
        assertTrue(times.lightStartMillis < times.targetAlarmMillis)
        assertTrue("Ringing deadline must be a user-visible alarm clock", times.targetAlarmMillis in alarmClockTimes)
        assertTrue(times.lightStartMillis in alarmClockTimes)

        scheduler.cancel(config.id)
        assertTrue(shadowAm.scheduledAlarms.none { it.alarmClockInfo?.triggerTime?.let(alarmClockTimes::contains) == true })
    }

    @Test
    fun lockscreenCard_activityStartedWithoutFocus_isNotVisible() {
        val controller = Robolectric.buildActivity(WakeAlarmActivity::class.java)
            .create().start().resume()
        val activity = controller.get()
        try {
            assertTrue("onStart alone must not suppress fullscreen recovery", !WakeAlarmActivity.isCurrentlyVisible)
            activity.onWindowFocusChanged(true)
            assertTrue(WakeAlarmActivity.isCurrentlyVisible)
            activity.onWindowFocusChanged(false)
            assertTrue(!WakeAlarmActivity.isCurrentlyVisible)
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun interactiveLockscreenWithoutFocus_keepsRecoveryUntilDismiss() {
        checkRecoveryWithoutFocus(overlays = false)
    }

    @Test
    fun attachedOverlayDoesNotProveLockscreenHandoff() {
        checkRecoveryWithoutFocus(overlays = true)
    }

    private fun checkRecoveryWithoutFocus(overlays: Boolean) {
        ShadowSettings.setCanDrawOverlays(overlays)
        val pm = app.getSystemService(Context.POWER_SERVICE) as PowerManager
        shadowOf(pm).setIsInteractive(true)
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val start = Intent(app, WakeForegroundService::class.java).apply {
            action = WakeForegroundService.ACTION_START_DEMO
        }
        val controller = Robolectric.buildService(WakeForegroundService::class.java, start).create()
        try {
            val service = controller.get()
            service.onStartCommand(start, 0, 1)
            val main = shadowOf(Looper.getMainLooper())
            main.idleFor(java.time.Duration.ofSeconds(2))
            assertNotNull("Screen on with no focused alarm must retry", shadowOf(nm).getNotification(7002)?.fullScreenIntent)
            service.onStartCommand(Intent(start).setAction(WakeForegroundService.ACTION_DISMISS), 0, 2)
            main.idleFor(java.time.Duration.ofSeconds(3))
            assertEquals(WakePhase.IDLE, WakeForegroundService.runtimeState.value.phase)
            assertEquals(null, shadowOf(nm).getNotification(7002))
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun lowImportanceChannel_isReportedByGuard() {
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = nm.getNotificationChannel(DawnWakeApp.CHANNEL_ALARM_FULLSCREEN)
        channel.importance = NotificationManager.IMPORTANCE_LOW
        nm.createNotificationChannel(channel)
        assertEquals(NotificationManager.IMPORTANCE_LOW, nm.getNotificationChannel(channel.id).importance)
        val guard = com.dawnwake.app.system.PermissionGuardHelper.inspect(app)
        assertTrue(guard.items.any { it.id == "alarm_channel" && it.isRequired && !it.isGranted })
    }

    @Test
    fun fallbackOverlay_doesNotTakeFocusFromAlarmWindow() {
        ShadowSettings.setCanDrawOverlays(true)
        val overlay = com.dawnwake.app.ui.wake.SunriseOverlayController(app, {}, {})
        try {
            overlay.showOrUpdate(com.dawnwake.app.data.WakeRuntimeState(phase = WakePhase.LIGHT_RAMPING))
            assertTrue(overlay.isShowing)
            val params = org.robolectric.util.ReflectionHelpers.getField<WindowManager.LayoutParams>(overlay, "layoutParams")
            assertTrue("Overlay must leave focus to alarm", params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE != 0)
        } finally {
            overlay.hide()
        }
    }

    @Test
    fun dismissBeforeDelayedActivity_cancelsThePendingDemoLaunch() {
        val manager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val alarms = shadowOf(manager)
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        assertTrue(AlarmScheduler(app).scheduleLockscreenWakeTest(10))
        val delayedLaunch = alarms.scheduledAlarms.single { it.alarmClockInfo == null }.operation
        val request = Intent(app, WakeForegroundService::class.java).apply {
            action = WakeForegroundService.ACTION_START_DEMO
        }
        val controller = Robolectric.buildService(WakeForegroundService::class.java, request).create()
        try {
            controller.get().onStartCommand(request, 0, 1)
            controller.get().onStartCommand(Intent(request).setAction(WakeForegroundService.ACTION_DISMISS), 0, 2)
            assertTrue("Dismiss must cancel delayed activity", alarms.scheduledAlarms.none { it.operation == delayedLaunch })
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun sunrisePaletteMath_startsWithVisible1600kEmberAndEndsAt5600kDaylight() {
        val (_, _, startK) = SunrisePaletteMath.colorsFor(0f)
        val (_, _, peakK) = SunrisePaletteMath.colorsFor(1f)
        assertEquals(1600, startK)
        assertEquals(5600, peakK)
    }

    @Test
    fun backgroundService_whenScreenIsOff_immediatelyEntersRampingAndPostsFullScreenIntent() {
        // 模拟：App 已切入后台（isCurrentlyVisible = false）且手机处于息屏状态（isInteractive = false）
        WakeAlarmActivity.isCurrentlyVisible = false
        val pm = app.getSystemService(Context.POWER_SERVICE) as PowerManager
        shadowOf(pm).setIsInteractive(false)
        ShadowSettings.setCanDrawOverlays(true)

        val now = System.currentTimeMillis()
        val serviceIntent = Intent(app, WakeForegroundService::class.java).apply {
            action = WakeForegroundService.ACTION_START_DEMO
            putExtra(AlarmTriggerReceiver.EXTRA_LIGHT_START_MILLIS, now)
            putExtra(AlarmTriggerReceiver.EXTRA_TARGET_ALARM_MILLIS, now + 15_000L)
        }

        val serviceController = Robolectric.buildService(WakeForegroundService::class.java, serviceIntent)
            .create()
        serviceController.get().onStartCommand(serviceIntent, 0, 1)

        // 验证 1：onStartCommand 返回瞬间（0ms），phase 已经同步进入 LIGHT_RAMPING（彻底杜绝首帧 IDLE 竞态自毁！）
        assertEquals(
            "Service must enter LIGHT_RAMPING synchronously on start!",
            WakePhase.LIGHT_RAMPING,
            WakeForegroundService.runtimeState.value.phase
        )

        // 验证 2：v2.0.2 首条前台通知（ID=7001）自身在 0ms 即直接携带 FullScreenIntent，避免普通通知先点亮锁屏导致 FSI 降级
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val fsiNotif = shadowOf(serviceController.get()).lastForegroundNotification
            ?: shadowOf(nm).getNotification(7001)

        assertNotNull("Foreground notification must be posted immediately on start", fsiNotif)
        assertNotNull("First foreground notification must directly carry fullScreenIntent", fsiNotif!!.fullScreenIntent)
        val fsiChannel = nm.getNotificationChannel(DawnWakeApp.CHANNEL_ALARM_FULLSCREEN)
        assertNotNull("v3 FullScreenIntent channel must exist", fsiChannel)
        assertNotNull("v3 FullScreenIntent channel must attach 0dB silent WAV sound URI so ColorOS wakes screen", fsiChannel!!.sound)

        // API 34 的通知延迟策略没有公开 getter，仅在 Robolectric 中读取平台字段。
        val behavior = org.robolectric.util.ReflectionHelpers.getField<Int>(fsiNotif, "mFgsDeferBehavior")
        assertEquals(android.app.Notification.FOREGROUND_SERVICE_IMMEDIATE, behavior)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(800))
        val screenLock = requireNotNull(ShadowPowerManager.getLatestWakeLock())
        assertEquals("Glimmer:ScreenWakeHandoff", shadowOf(screenLock).tag)
        assertTrue(screenLock.isHeld)

        // 验证关闭指令能干净重置状态并取消 7002 全屏通知
        val dismissIntent = Intent(app, WakeForegroundService::class.java).apply {
            action = WakeForegroundService.ACTION_DISMISS
        }
        serviceController.get().onStartCommand(dismissIntent, 0, 2)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(3))
        assertTrue(!screenLock.isHeld)
        assertEquals(null, shadowOf(nm).getNotification(7002))
        assertEquals(WakePhase.IDLE, WakeForegroundService.runtimeState.value.phase)
        serviceController.destroy()
    }
}

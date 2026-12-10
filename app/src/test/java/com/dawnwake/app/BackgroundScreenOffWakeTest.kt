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

        // 等待 DataStore IO 协程完成并派发独立 FullScreenIntent (ID=7002)
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        var fsiNotif = shadowOf(nm).getNotification(7002)
        val deadline = System.currentTimeMillis() + 10_000L
        while (fsiNotif == null && System.currentTimeMillis() < deadline) {
            Thread.sleep(25)
            shadowOf(Looper.getMainLooper()).idle()
            fsiNotif = shadowOf(nm).getNotification(7002)
        }

        assertNotNull("Dedicated FullScreenIntent notification (7002) must be posted", fsiNotif)
        assertNotNull("Notification 7002 must carry a valid fullScreenIntent", fsiNotif!!.fullScreenIntent)
        val fsiChannel = nm.getNotificationChannel(DawnWakeApp.CHANNEL_ALARM_FULLSCREEN)
        assertNotNull("v3 FullScreenIntent channel must exist", fsiChannel)
        assertNotNull("v3 FullScreenIntent channel must attach 0dB silent WAV sound URI so ColorOS wakes screen", fsiChannel!!.sound)

        // 推进 700ms，验证物理屏幕唤醒锁已跟进获取
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(700))
        val latestWakeLock = ShadowPowerManager.getLatestWakeLock()
        assertNotNull("Physical screen handoff WakeLock must be acquired", latestWakeLock)

        // 验证关闭指令能干净重置状态并取消 7002 全屏通知
        val dismissIntent = Intent(app, WakeForegroundService::class.java).apply {
            action = WakeForegroundService.ACTION_DISMISS
        }
        serviceController.get().onStartCommand(dismissIntent, 0, 2)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(WakePhase.IDLE, WakeForegroundService.runtimeState.value.phase)
        serviceController.destroy()
    }
}

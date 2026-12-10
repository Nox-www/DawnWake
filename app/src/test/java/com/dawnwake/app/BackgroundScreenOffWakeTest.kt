package com.dawnwake.app

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import com.dawnwake.app.data.WakePhase
import com.dawnwake.app.receiver.AlarmTriggerReceiver
import com.dawnwake.app.scheduler.AlarmScheduler
import com.dawnwake.app.service.WakeForegroundService
import com.dawnwake.app.ui.wake.WakeAlarmActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun scheduleLockscreenWakeTest_registersDirectAlarmClockActivityAndBackup() {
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

        val nextAlarmClock = alarmManager.nextAlarmClock
        assertNotNull("AlarmClockInfo must be registered in system AlarmManager", nextAlarmClock)
        assertTrue(
            "Scheduled trigger time must be in the future",
            nextAlarmClock!!.triggerTime > System.currentTimeMillis()
        )
    }

    @Test
    fun wakeAlarmActivity_launchedFromBackgroundWhilePhaseIsIdle_doesNotSelfFinish() {
        // 复现旧版致命竞态：启动首帧 runtimeState.phase 为 IDLE 时，Activity 绝不能误调 finish() 自毁！
        assertEquals(WakePhase.IDLE, WakeForegroundService.runtimeState.value.phase)

        val launchIntent = Intent(app, WakeAlarmActivity::class.java).apply {
            action = WakeAlarmActivity.ACTION_ALARM_CLOCK_DIRECT_LAUNCH
            putExtra(WakeAlarmActivity.EXTRA_FROM_ALARM_CLOCK, true)
            putExtra(WakeAlarmActivity.EXTRA_IS_DEMO, true)
            val now = System.currentTimeMillis()
            putExtra(AlarmTriggerReceiver.EXTRA_LIGHT_START_MILLIS, now)
            putExtra(AlarmTriggerReceiver.EXTRA_TARGET_ALARM_MILLIS, now + 15_000L)
        }

        val controller = Robolectric.buildActivity(WakeAlarmActivity::class.java, launchIntent)
            .create()
            .start()
            .resume()
            .visible()

        shadowOf(Looper.getMainLooper()).idle()

        val activity = controller.get()
        assertFalse("WakeAlarmActivity must NOT self-destruct on initial IDLE state!", activity.isFinishing)
        assertTrue("WakeAlarmActivity must mark itself visible", WakeAlarmActivity.isCurrentlyVisible)
        assertTrue(
            "Initial screenBrightness must be raised to >= 0.06f immediately",
            activity.window.attributes.screenBrightness >= 0.06f
        )

        controller.pause().stop().destroy()
    }

    @Test
    fun backgroundService_whenScreenIsOff_postsFullScreenIntentWhileNonInteractive() {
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

        // 执行主线程即时协程（尚未到 600ms 延迟唤醒锁）
        shadowOf(Looper.getMainLooper()).idle()

        // 验证 1：状态已同步切换为 LIGHT_RAMPING
        assertEquals(WakePhase.LIGHT_RAMPING, WakeForegroundService.runtimeState.value.phase)

        // 验证 2：独立通知 ID=7002 已携非空 fullScreenIntent 发出
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val fsiNotif = shadowOf(nm).getNotification(7002)
        assertNotNull("Dedicated FullScreenIntent notification (7002) must be posted", fsiNotif)
        assertNotNull("Notification 7002 must carry a valid fullScreenIntent", fsiNotif.fullScreenIntent)

        // 验证 3：推进 700ms 后，物理屏幕唤醒锁（SCREEN_BRIGHT_WAKE_LOCK | ACQUIRE_CAUSES_WAKEUP）已兜底生效
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(700))
        val latestWakeLock = ShadowPowerManager.getLatestWakeLock()
        assertNotNull("Physical screen handoff WakeLock must be acquired after FSI dispatch", latestWakeLock)

        // 清理关闭
        val dismissIntent = Intent(app, WakeForegroundService::class.java).apply {
            action = WakeForegroundService.ACTION_DISMISS
        }
        serviceController.get().onStartCommand(dismissIntent, 0, 2)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(WakePhase.IDLE, WakeForegroundService.runtimeState.value.phase)
        serviceController.destroy()
    }
}

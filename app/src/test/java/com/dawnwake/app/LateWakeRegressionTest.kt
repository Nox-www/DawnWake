package com.dawnwake.app

import android.app.Application
import android.content.Intent
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import com.dawnwake.app.data.WakePhase
import com.dawnwake.app.engine.LightCurveEngine
import com.dawnwake.app.receiver.AlarmTriggerReceiver
import com.dawnwake.app.service.WakeForegroundService
import com.dawnwake.app.ui.wake.SunrisePaletteMath
import com.dawnwake.app.ui.wake.WakeAlarmActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = DawnWakeApp::class)
@LooperMode(LooperMode.Mode.PAUSED)
class LateWakeRegressionTest {
    @Before
    fun setUp() {
        WakeForegroundService.resetStateForTesting()
        WakeAlarmActivity.isCurrentlyVisible = false
        // Keep the simulated target positive even on an elapsed-time clock starting at 100 ms.
        SystemClock.setCurrentTimeMillis((7 * 60L + 17L) * 60_000L)
    }

    @After
    fun tearDown() {
        WakeAlarmActivity.isCurrentlyVisible = false
        WakeForegroundService.resetStateForTesting()
    }

    @Test fun backupAt0717_for0710_ringsAndReachesPeakImmediately() {
        verifyLateDelivery(WakeForegroundService.ACTION_TRIGGER_ALARM_BACKUP)
    }

    @Test fun delayedSunriseAt0717_for0710_alsoRingsAndReachesPeakImmediately() {
        verifyLateDelivery(WakeForegroundService.ACTION_START_LIGHT_WAKE)
    }

    private fun verifyLateDelivery(actionName: String) {
        val app = ApplicationProvider.getApplicationContext<Application>()
        // Same timeline on the JVM wall clock and on Robolectric's simulated clock:
        // 06:40 planned sunrise, 07:10 alarm, 07:17 first actual delivery.
        val delivery = System.currentTimeMillis()
        val target = delivery - 7 * 60_000L
        val request = Intent(app, WakeForegroundService::class.java).apply {
            action = actionName
            putExtra(AlarmTriggerReceiver.EXTRA_LIGHT_START_MILLIS, target - 30 * 60_000L)
            putExtra(AlarmTriggerReceiver.EXTRA_TARGET_ALARM_MILLIS, target)
        }
        val controller = Robolectric.buildService(WakeForegroundService::class.java, request).create()
        try {
            val service = controller.get()
            service.onStartCommand(request, 0, 1)
            val state = WakeForegroundService.runtimeState.value
            assertEquals(WakePhase.ALARM_RINGING, state.phase)
            assertEquals(1f, state.progress, 0f)
            val light = LightCurveEngine.continuousIntensity(state.progress, state.curveType)
            assertEquals(5600, SunrisePaletteMath.colorsFor(light).third)
            assertEquals(1f, 0.06f + light * 0.94f, 0.0001f)

            // A delayed direct launch and a duplicate backup must not restart the wake phase.
            service.onStartCommand(Intent(request).setAction(WakeForegroundService.ACTION_START_LIGHT_WAKE), 0, 2)
            service.onStartCommand(Intent(request).setAction(WakeForegroundService.ACTION_TRIGGER_ALARM_BACKUP), 0, 3)
            assertEquals(WakePhase.ALARM_RINGING, WakeForegroundService.runtimeState.value.phase)
            assertEquals(1f, WakeForegroundService.runtimeState.value.progress, 0f)
        } finally {
            controller.destroy()
        }
    }
}

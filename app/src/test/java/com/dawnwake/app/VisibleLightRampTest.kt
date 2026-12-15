package com.dawnwake.app

import com.dawnwake.app.engine.VisibleLightRamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VisibleLightRampTest {
    @Test fun visibleOnlyTenSecondsBeforeDeadline_startsDimAndRisesWithoutJumping() {
        val ramp = VisibleLightRamp()
        assertEquals(0f, ramp.sample(420_000L, 10_000L, true), 0f)
        val first = ramp.sample(421_000L, 9_000L, true)
        assertTrue(first in 0.01f..0.02f)
        assertTrue(ramp.sample(422_000L, 8_000L, true) > first)
    }

    @Test fun normalThirtyMinuteSunrise_reachesPeakAtDeadline() {
        val ramp = VisibleLightRamp()
        for (i in 0..1_800) {
            val value = ramp.sample(i * 1_000L, (1_800 - i) * 1_000L, true)
            assertEquals(i / 1_800f, value, 1e-5f)
        }
    }

    @Test fun blockedLockscreen_doesNotAccumulateInvisibleLight() {
        val ramp = VisibleLightRamp()
        for (i in 0..1_749) ramp.sample(i * 1_000L, (1_800 - i) * 1_000L, false)
        assertEquals(0f, ramp.sample(1_750_000L, 50_000L, true), 0f)
        assertTrue(ramp.sample(1_751_000L, 49_000L, true) in 0.01f..0.02f)
    }

    @Test fun interruptedMidWindow_usesTimeLeftWithoutJumping() {
        val ramp = VisibleLightRamp()
        for (i in 0..60) ramp.sample(i * 1_000L, (120 - i) * 1_000L, true)
        assertEquals(0.5f, ramp.progress, 1e-5f)
        assertEquals(0.5f, ramp.sample(60_000L, 60_000L, true), 1e-5f)
        assertTrue(ramp.sample(100_000L, 20_000L, true) in 0.5f..0.521f)
    }

    @Test fun timeHidden_doesNotCountOnResume() {
        val ramp = VisibleLightRamp()
        ramp.sample(0L, 600_000L, true)
        val before = ramp.sample(1_000L, 599_000L, true)
        ramp.sample(2_000L, 598_000L, false)
        assertEquals(before, ramp.sample(500_000L, 100_000L, true), 0f)
    }

    @Test fun demo_remainsFifteenSeconds() {
        val ramp = VisibleLightRamp(minimumFadeMs = 15_000L)
        for (i in 0..125) ramp.sample(i * 120L, 15_000L - i * 120L, true)
        assertEquals(1f, ramp.progress, 1e-5f)
    }
}

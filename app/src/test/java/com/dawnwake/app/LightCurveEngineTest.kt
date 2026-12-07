package com.dawnwake.app

import com.dawnwake.app.data.LightCurveType
import com.dawnwake.app.engine.LightCurveEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LightCurveEngineTest {

    @Test
    fun oppoFourLevelNaturalSunrise_allocatesLongestDurationToLevel1() {
        val schedule = LightCurveEngine.buildTorchSchedule(
            maxLevel = 4,
            durationMinutes = 30,
            curveType = LightCurveType.NATURAL_SUNRISE
        )
        assertEquals(4, schedule.size)
        val d1 = schedule[0].endMinuteOffset - schedule[0].startMinuteOffset
        val d2 = schedule[1].endMinuteOffset - schedule[1].startMinuteOffset
        val d3 = schedule[2].endMinuteOffset - schedule[2].startMinuteOffset
        val d4 = schedule[3].endMinuteOffset - schedule[3].startMinuteOffset

        // Weber-Fechner 指数曲线下，1 档微光持续最长，后续逐档缩短以匹配人眼对数感知
        assertTrue("Level 1 ($d1) should be longer than Level 2 ($d2)", d1 > d2)
        assertTrue("Level 2 ($d2) should be longer than Level 3 ($d3)", d2 > d3)
        assertTrue("Level 3 ($d3) should be longer than Level 4 ($d4)", d3 > d4)
    }

    @Test
    fun torchLevelForProgress_reachesPeakAtEnd() {
        val levelAtStart = LightCurveEngine.torchLevelForProgress(0f, 4, LightCurveType.NATURAL_SUNRISE)
        val levelAtEnd = LightCurveEngine.torchLevelForProgress(1f, 4, LightCurveType.NATURAL_SUNRISE)
        assertEquals(1, levelAtStart)
        assertEquals(4, levelAtEnd)
    }
}

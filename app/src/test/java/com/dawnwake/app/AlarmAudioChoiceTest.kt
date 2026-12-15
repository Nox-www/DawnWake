package com.dawnwake.app

import com.dawnwake.app.data.AlarmSoundPreset
import com.dawnwake.app.data.CustomAudioTrack
import com.dawnwake.app.data.WakeAlarmConfig
import com.dawnwake.app.engine.alarmPlaybackGain
import com.dawnwake.app.engine.chooseAlarmAudioUri
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlarmAudioChoiceTest {
    private val a = CustomAudioTrack("content://music/a", "A")
    private val b = CustomAudioTrack("content://music/b", "B")
    private val config = WakeAlarmConfig(
        soundPreset = AlarmSoundPreset.CUSTOM_MP3,
        customAudioTracks = listOf(a, b),
        customAudioUri = b.uri
    )

    @Test fun shuffleOffUsesSelectedTrackOrFirstRemaining() {
        assertEquals(b.uri, chooseAlarmAudioUri(config))
        assertEquals(a.uri, chooseAlarmAudioUri(config.copy(customAudioUri = "removed")))
    }

    @Test fun shuffleDrawsOnceFromUniqueTracksWhenAlarmStarts() {
        var draws = 0
        val random = object : Random() {
            override fun nextBits(bitCount: Int): Int = error("Unexpected draw")
            override fun nextInt(until: Int): Int {
                assertEquals(2, until)
                return draws++
            }
        }
        val playlist = config.copy(
            customAudioTracks = listOf(a, b, a, CustomAudioTrack("", "missing")),
            shuffleCustomAudio = true
        )
        assertEquals(a.uri, chooseAlarmAudioUri(playlist, random))
        assertEquals(1, draws)
        assertEquals(b.uri, chooseAlarmAudioUri(playlist, random))
        assertEquals(2, draws)
    }

    @Test fun legacySingleTrackAndEmptyConfigPreserveFallbacks() {
        val legacy = config.copy(customAudioTracks = emptyList(), shuffleCustomAudio = true)
        assertEquals(b.uri, chooseAlarmAudioUri(legacy))
        assertNull(chooseAlarmAudioUri(legacy.copy(customAudioUri = " ")))
        assertNull(chooseAlarmAudioUri(config.copy(soundPreset = AlarmSoundPreset.CELTIC_HARP)))
    }

    @Test fun lateStartUsesFullConfiguredGainFromFirstSample() {
        assertEquals(1f, alarmPlaybackGain(0, 0), 0f)
        assertEquals(1f, alarmPlaybackGain(0, 60), 0f)
        assertEquals(0.06f, alarmPlaybackGain(25, 0), 0f)
        assertEquals(0.5f, alarmPlaybackGain(25, 12_500), 0f)
        assertEquals(1f, alarmPlaybackGain(25, 30_000), 0f)
    }
}

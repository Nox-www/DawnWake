package com.dawnwake.app

import com.dawnwake.app.data.AlarmSoundPreset
import com.dawnwake.app.data.CustomAudioTrack
import com.dawnwake.app.data.WakeAlarmConfig
import com.dawnwake.app.data.removeCustomTrack
import com.dawnwake.app.data.selectCustomTrack
import com.dawnwake.app.data.withImportedTracks
import com.dawnwake.app.scheduler.AlarmScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class CustomAudioLibraryTest {
    private val a = CustomAudioTrack("content://a", "A")
    private val b = CustomAudioTrack("content://b", "B")
    private val c = CustomAudioTrack("content://c", "C")
    private val alarm = WakeAlarmConfig(hour = 7, minute = 10, enabled = true)

    @Test fun multipleSelectionsAppendAndDeduplicateByUri() {
        val first = alarm.withImportedTracks(listOf(a, b, a))
        val second = first.withImportedTracks(listOf(a.copy(name = "duplicate"), c))
        assertEquals(listOf(a, b, c), second.customAudioTracks)
        assertEquals(a.uri, second.customAudioUri)
        assertEquals(AlarmSoundPreset.CUSTOM_MP3, second.soundPreset)
        assertFalse(second.shuffleCustomAudio)
        assertFalse(AlarmScheduler.needsReschedule(alarm, second))
    }

    @Test fun manualSelectionDisablesShuffleAndIsRetainedOnAppend() {
        val playlist = alarm.withImportedTracks(listOf(a, b)).copy(shuffleCustomAudio = true)
        val fixed = playlist.selectCustomTrack(b.uri).withImportedTracks(listOf(c))
        assertFalse(fixed.shuffleCustomAudio)
        assertEquals(b.uri, fixed.customAudioUri)
        assertEquals(b.name, fixed.customAudioName)
        assertEquals(fixed, fixed.selectCustomTrack("nonexistent"))
    }

    @Test fun removingSelectedTrackPicksRemainingThenFallsBackToBuiltIn() {
        val two = alarm.withImportedTracks(listOf(a, b)).copy(shuffleCustomAudio = true)
        val one = two.removeCustomTrack(a.uri)
        assertEquals(b.uri, one.customAudioUri)
        assertFalse(one.shuffleCustomAudio)
        val empty = one.removeCustomTrack(b.uri)
        assertEquals(emptyList<CustomAudioTrack>(), empty.customAudioTracks)
        assertNull(empty.customAudioUri)
        assertNull(empty.customAudioName)
        assertEquals(AlarmSoundPreset.RHODES_DAWN, empty.soundPreset)
    }

    @Test fun editingInactivePlaylistDoesNotReplaceBuiltInSelection() {
        val selected = alarm.withImportedTracks(listOf(a)).copy(soundPreset = AlarmSoundPreset.CELTIC_HARP)
        assertEquals(AlarmSoundPreset.CELTIC_HARP, selected.removeCustomTrack(a.uri).soundPreset)
        assertEquals(selected, selected.withImportedTracks(emptyList()))
    }
}

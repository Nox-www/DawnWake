package com.dawnwake.app

import com.dawnwake.app.data.CustomAudioLibrary
import com.dawnwake.app.data.CustomAudioTrack
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CustomAudioStorageTest {
    private val a = CustomAudioTrack("content://a?next=1&key=x", "雨，铃\n\"晨\".mp3")
    private val b = CustomAudioTrack("content://b", "B")

    @Test fun singleLegacyChoiceMigratesWithoutLosingItsName() {
        assertEquals(listOf(a), CustomAudioLibrary.decode(null, a.uri, a.name))
        assertEquals(emptyList<CustomAudioTrack>(), CustomAudioLibrary.decode(null, null, null))
    }

    @Test fun orderedTracksAndNamesRoundTripIncludingSeparatorsAndUnicode() {
        val saved = CustomAudioLibrary.encode(listOf(b, a, b))
        assertEquals(listOf(b, a), CustomAudioLibrary.decode(saved, a.uri, a.name))
    }

    @Test fun malformedDataUsesLegacyButExplicitlyClearedListStaysEmpty() {
        assertEquals(listOf(a), CustomAudioLibrary.decode("invalid", a.uri, a.name))
        assertEquals(emptyList<CustomAudioTrack>(), CustomAudioLibrary.decode("[]", a.uri, a.name))
    }
}

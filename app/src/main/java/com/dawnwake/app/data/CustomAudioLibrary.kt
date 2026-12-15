package com.dawnwake.app.data

import org.json.JSONArray
import org.json.JSONObject

/** A persisted OpenDocument grant; removing a track never deletes the source file. */
data class CustomAudioTrack(val uri: String, val name: String)

internal object CustomAudioLibrary {
    // Preserve picker order and arbitrary punctuation in display names.
    fun encode(tracks: List<CustomAudioTrack>): String = JSONArray().apply {
        tracks.distinctBy { it.uri }.forEach {
            put(JSONObject().put("uri", it.uri).put("name", it.name))
        }
    }.toString()

    fun decode(raw: String?, previousUri: String?, previousName: String?): List<CustomAudioTrack> {
        val stored = raw?.let { runCatching { JSONArray(it) }.getOrNull() }
        if (stored != null) {
            val tracks = buildList {
                for (i in 0 until stored.length()) {
                    val item = stored.optJSONObject(i) ?: continue
                    val uri = item.opt("uri") as? String ?: continue
                    if (uri.isBlank()) continue
                    add(CustomAudioTrack(uri, (item.opt("name") as? String).displayName()))
                }
            }.distinctBy { it.uri }
            if (tracks.isNotEmpty() || stored.length() == 0) return tracks
        }
        // v2.1.0 kept one URI only. Migrate on read and persist on the next save.
        if (previousUri.isNullOrBlank()) return emptyList()
        return listOf(CustomAudioTrack(previousUri, previousName.displayName()))
    }

    private fun String?.displayName(): String = this?.takeIf { it.isNotBlank() } ?: "已导入音频"
}

internal fun WakeAlarmConfig.withImportedTracks(incoming: List<CustomAudioTrack>): WakeAlarmConfig {
    val additions = incoming.filter { it.uri.isNotBlank() }.distinctBy { it.uri }
    if (additions.isEmpty()) return this
    val merged = (customAudioTracks + additions).distinctBy { it.uri }
    val selected = merged.firstOrNull { it.uri == customAudioUri } ?: merged.first()
    return copy(
        soundPreset = AlarmSoundPreset.CUSTOM_MP3,
        customAudioTracks = merged, customAudioUri = selected.uri, customAudioName = selected.name
    )
}

internal fun WakeAlarmConfig.selectCustomTrack(uri: String): WakeAlarmConfig {
    val track = customAudioTracks.firstOrNull { it.uri == uri } ?: return this
    return copy(
        soundPreset = AlarmSoundPreset.CUSTOM_MP3, customAudioUri = track.uri,
        customAudioName = track.name, shuffleCustomAudio = false
    )
}

internal fun WakeAlarmConfig.removeCustomTrack(uri: String): WakeAlarmConfig {
    val remaining = customAudioTracks.filterNot { it.uri == uri }
    if (remaining.size == customAudioTracks.size) return this
    val selected = remaining.firstOrNull { it.uri == customAudioUri } ?: remaining.firstOrNull()
    return copy(
        customAudioTracks = remaining,
        customAudioUri = selected?.uri, customAudioName = selected?.name,
        shuffleCustomAudio = shuffleCustomAudio && remaining.size > 1,
        soundPreset = if (selected == null && soundPreset == AlarmSoundPreset.CUSTOM_MP3) {
            AlarmSoundPreset.RHODES_DAWN
        } else soundPreset
    )
}

package com.dawnwake.app.engine

import com.dawnwake.app.data.AlarmSoundPreset
import com.dawnwake.app.data.WakeAlarmConfig
import kotlin.random.Random

/** A late alarm bypasses the fade, not the user's headset volume setting. */
internal fun alarmPlaybackGain(fadeInSeconds: Int, elapsedMillis: Long): Float =
    if (fadeInSeconds <= 0) 1f
    else (elapsedMillis.toFloat() / (fadeInSeconds * 1000f)).coerceIn(0.06f, 1f)

/** Resolve once per activation, not on every loop, progress tick or backup delivery. */
internal fun chooseAlarmAudioUri(
    config: WakeAlarmConfig,
    random: Random = Random.Default
): String? {
    if (config.soundPreset != AlarmSoundPreset.CUSTOM_MP3) return null
    val selected = config.customAudioUri?.takeIf { it.isNotBlank() }
    val choices = config.customAudioTracks.map { it.uri }.filter { it.isNotBlank() }.distinct()
    return when {
        choices.isEmpty() -> selected // Legacy single-file configuration.
        config.shuffleCustomAudio && choices.size > 1 -> choices.random(random)
        selected != null && selected in choices -> selected
        else -> choices.first()
    }
}

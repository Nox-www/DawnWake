package com.dawnwake.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "dawn_wake_prefs")

class AlarmRepository(private val context: Context) {

    private object Keys {
        val HOUR = intPreferencesKey("alarm_hour")
        val MINUTE = intPreferencesKey("alarm_minute")
        val ENABLED = booleanPreferencesKey("alarm_enabled")
        val REPEAT_DAYS = stringSetPreferencesKey("alarm_repeat_days")
        val LIGHT_SOURCE = stringPreferencesKey("light_source_mode")
        val LIGHT_DURATION = intPreferencesKey("light_duration_min")
        val CURVE_TYPE = stringPreferencesKey("light_curve_type")
        val HEADPHONE_AUDIO = booleanPreferencesKey("headphone_audio")
        val SOUND_PRESET = stringPreferencesKey("alarm_sound_preset")
        val CUSTOM_AUDIO_TRACKS = stringPreferencesKey("custom_audio_tracks_v1")
        val SHUFFLE_CUSTOM_AUDIO = booleanPreferencesKey("shuffle_custom_audio")
        val CUSTOM_AUDIO_URI = stringPreferencesKey("custom_audio_uri")
        val CUSTOM_AUDIO_NAME = stringPreferencesKey("custom_audio_name")
        val AUTO_HEADPHONE_VOLUME = intPreferencesKey("auto_headphone_volume_pct")
        val AUDIO_FADE_IN = intPreferencesKey("audio_fade_in_sec")
        val MICRO_VIBRATION = booleanPreferencesKey("micro_vibration")
        val VIBRATION_MODE = stringPreferencesKey("vibration_mode")
        val VIBRATION_AMPLITUDE = intPreferencesKey("vibration_amplitude")
        val VIBRATION_CHILD_LOCK = booleanPreferencesKey("vibration_child_lock")
        val LABEL = stringPreferencesKey("alarm_label")
    }

    val alarmConfigFlow: Flow<WakeAlarmConfig> = context.dataStore.data.map { prefs ->
        val repeatSet = prefs[Keys.REPEAT_DAYS]
            ?.mapNotNull { it.toIntOrNull() }
            ?.toSet()
            ?: setOf(1, 2, 3, 4, 5)

        val lightSource = prefs[Keys.LIGHT_SOURCE]
            ?.let { runCatching { LightSourceMode.valueOf(it) }.getOrNull() }
            ?: LightSourceMode.SCREEN_SUNRISE

        val curve = prefs[Keys.CURVE_TYPE]
            ?.let { runCatching { LightCurveType.valueOf(it) }.getOrNull() }
            ?: LightCurveType.NATURAL_SUNRISE

        val soundPreset = prefs[Keys.SOUND_PRESET]
            ?.let { runCatching { AlarmSoundPreset.valueOf(it) }.getOrNull() }
            ?: AlarmSoundPreset.RHODES_DAWN

        val vibrationMode = prefs[Keys.VIBRATION_MODE]
            ?.let { runCatching { VibrationPatternMode.valueOf(it) }.getOrNull() }
            ?: VibrationPatternMode.FOLLOW_MELODY

        val savedUri = prefs[Keys.CUSTOM_AUDIO_URI]
        val tracks = CustomAudioLibrary.decode(
            prefs[Keys.CUSTOM_AUDIO_TRACKS], savedUri, prefs[Keys.CUSTOM_AUDIO_NAME]
        )
        val selected = tracks.firstOrNull { it.uri == savedUri } ?: tracks.firstOrNull()

        WakeAlarmConfig(
            id = 1,
            hour = prefs[Keys.HOUR] ?: 7,
            minute = prefs[Keys.MINUTE] ?: 0,
            enabled = prefs[Keys.ENABLED] ?: false,
            repeatDays = repeatSet,
            lightSourceMode = lightSource,
            lightDurationMinutes = prefs[Keys.LIGHT_DURATION] ?: 30,
            curveType = curve,
            headphoneAudioEnabled = prefs[Keys.HEADPHONE_AUDIO] ?: true,
            soundPreset = soundPreset,
            customAudioTracks = tracks,
            shuffleCustomAudio = prefs[Keys.SHUFFLE_CUSTOM_AUDIO] == true && tracks.size > 1,
            customAudioUri = selected?.uri,
            customAudioName = selected?.name,
            autoHeadphoneVolumePercent = (prefs[Keys.AUTO_HEADPHONE_VOLUME] ?: 35).coerceIn(0, 100),
            audioFadeInSeconds = prefs[Keys.AUDIO_FADE_IN] ?: 25,
            microVibrationEnabled = prefs[Keys.MICRO_VIBRATION] ?: true,
            vibrationMode = vibrationMode,
            vibrationAmplitude = (prefs[Keys.VIBRATION_AMPLITUDE] ?: 24).coerceIn(10, 255),
            vibrationChildLock = prefs[Keys.VIBRATION_CHILD_LOCK] ?: false,
            label = prefs[Keys.LABEL] ?: "微光唤醒"
        )
    }

    suspend fun getAlarmConfig(): WakeAlarmConfig = alarmConfigFlow.first()

    suspend fun saveAlarmConfig(config: WakeAlarmConfig) {
        context.dataStore.edit { prefs ->
            prefs[Keys.HOUR] = config.hour.coerceIn(0, 23)
            prefs[Keys.MINUTE] = config.minute.coerceIn(0, 59)
            prefs[Keys.ENABLED] = config.enabled
            prefs[Keys.REPEAT_DAYS] = config.repeatDays.map { it.toString() }.toSet()
            prefs[Keys.LIGHT_SOURCE] = config.lightSourceMode.name
            prefs[Keys.LIGHT_DURATION] = config.lightDurationMinutes.coerceIn(5, 60)
            prefs[Keys.CURVE_TYPE] = config.curveType.name
            prefs[Keys.HEADPHONE_AUDIO] = config.headphoneAudioEnabled
            prefs[Keys.SOUND_PRESET] = config.soundPreset.name
            val tracks = config.customAudioTracks.ifEmpty {
                CustomAudioLibrary.decode(null, config.customAudioUri, config.customAudioName)
            }
            val selected = tracks.firstOrNull { it.uri == config.customAudioUri } ?: tracks.firstOrNull()
            prefs[Keys.CUSTOM_AUDIO_TRACKS] = CustomAudioLibrary.encode(tracks)
            prefs[Keys.SHUFFLE_CUSTOM_AUDIO] = config.shuffleCustomAudio && tracks.size > 1
            if (selected != null) {
                prefs[Keys.CUSTOM_AUDIO_URI] = selected.uri
                prefs[Keys.CUSTOM_AUDIO_NAME] = selected.name
            } else {
                prefs.remove(Keys.CUSTOM_AUDIO_URI)
                prefs.remove(Keys.CUSTOM_AUDIO_NAME)
            }
            prefs[Keys.AUTO_HEADPHONE_VOLUME] = config.autoHeadphoneVolumePercent.coerceIn(0, 100)
            prefs[Keys.AUDIO_FADE_IN] = config.audioFadeInSeconds.coerceIn(5, 60)
            prefs[Keys.MICRO_VIBRATION] = config.microVibrationEnabled
            prefs[Keys.VIBRATION_MODE] = config.vibrationMode.name
            prefs[Keys.VIBRATION_AMPLITUDE] = config.vibrationAmplitude.coerceIn(10, 255)
            prefs[Keys.VIBRATION_CHILD_LOCK] = config.vibrationChildLock
            prefs[Keys.LABEL] = config.label
        }
    }
}

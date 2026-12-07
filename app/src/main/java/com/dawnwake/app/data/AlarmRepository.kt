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
        val LIGHT_DURATION = intPreferencesKey("light_duration_min")
        val CURVE_TYPE = stringPreferencesKey("light_curve_type")
        val SCREEN_WARM_GLOW = booleanPreferencesKey("screen_warm_glow")
        val HEADPHONE_AUDIO = booleanPreferencesKey("headphone_audio")
        val AUDIO_FADE_IN = intPreferencesKey("audio_fade_in_sec")
        val MICRO_VIBRATION = booleanPreferencesKey("micro_vibration")
        val VIBRATION_AMPLITUDE = intPreferencesKey("vibration_amplitude")
        val LABEL = stringPreferencesKey("alarm_label")
    }

    val alarmConfigFlow: Flow<WakeAlarmConfig> = context.dataStore.data.map { prefs ->
        val repeatSet = prefs[Keys.REPEAT_DAYS]
            ?.mapNotNull { it.toIntOrNull() }
            ?.toSet()
            ?: setOf(1, 2, 3, 4, 5)

        val curve = prefs[Keys.CURVE_TYPE]
            ?.let { runCatching { LightCurveType.valueOf(it) }.getOrNull() }
            ?: LightCurveType.NATURAL_SUNRISE

        WakeAlarmConfig(
            id = 1,
            hour = prefs[Keys.HOUR] ?: 7,
            minute = prefs[Keys.MINUTE] ?: 0,
            enabled = prefs[Keys.ENABLED] ?: false,
            repeatDays = repeatSet,
            lightDurationMinutes = prefs[Keys.LIGHT_DURATION] ?: 30,
            curveType = curve,
            screenWarmGlowEnabled = prefs[Keys.SCREEN_WARM_GLOW] ?: true,
            headphoneAudioEnabled = prefs[Keys.HEADPHONE_AUDIO] ?: true,
            audioFadeInSeconds = prefs[Keys.AUDIO_FADE_IN] ?: 25,
            microVibrationEnabled = prefs[Keys.MICRO_VIBRATION] ?: true,
            vibrationAmplitude = (prefs[Keys.VIBRATION_AMPLITUDE] ?: 24).coerceIn(10, 60),
            label = prefs[Keys.LABEL] ?: "晨曦唤醒"
        )
    }

    suspend fun getAlarmConfig(): WakeAlarmConfig = alarmConfigFlow.first()

    suspend fun saveAlarmConfig(config: WakeAlarmConfig) {
        context.dataStore.edit { prefs ->
            prefs[Keys.HOUR] = config.hour.coerceIn(0, 23)
            prefs[Keys.MINUTE] = config.minute.coerceIn(0, 59)
            prefs[Keys.ENABLED] = config.enabled
            prefs[Keys.REPEAT_DAYS] = config.repeatDays.map { it.toString() }.toSet()
            prefs[Keys.LIGHT_DURATION] = config.lightDurationMinutes.coerceIn(5, 60)
            prefs[Keys.CURVE_TYPE] = config.curveType.name
            prefs[Keys.SCREEN_WARM_GLOW] = config.screenWarmGlowEnabled
            prefs[Keys.HEADPHONE_AUDIO] = config.headphoneAudioEnabled
            prefs[Keys.AUDIO_FADE_IN] = config.audioFadeInSeconds.coerceIn(5, 60)
            prefs[Keys.MICRO_VIBRATION] = config.microVibrationEnabled
            prefs[Keys.VIBRATION_AMPLITUDE] = config.vibrationAmplitude.coerceIn(10, 60)
            prefs[Keys.LABEL] = config.label
        }
    }
}

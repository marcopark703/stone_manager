package com.pantech.stonemanager.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pantech.stonemanager.protocol.MoodColorType
import com.pantech.stonemanager.protocol.WelcomeLightType
import com.pantech.stonemanager.visualizer.VisualizerMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.stoneDataStore: DataStore<Preferences> by preferencesDataStore(name = "stone_prefs")

enum class ThemePreference {
    SYSTEM, DARK, LIGHT
}

/** How the phone sends music while the STONE is connected over GAIA. */
enum class AudioOutputMode(val labelKo: String) {
    /** Try to also connect the STONE A2DP (speaker) profile when the GAIA link is up. */
    STONE_A2DP("스톤 오디오 함께 연결"),

    /** Never force A2DP: the STONE only runs the visualizer lamp and charges. */
    LAMP_ONLY("무드등·충전 전용");

    companion object {
        fun fromKey(key: String?): AudioOutputMode =
            entries.firstOrNull { it.name == key } ?: STONE_A2DP
    }
}

data class StonePersistedSettings(
    val lastDeviceMac: String = "",
    val lastDeviceName: String = "SKY STONE (SL-100)",
    val lampOn: Boolean = false,
    val lampBrightness: Int = 75,
    val lampPattern: MoodColorType = MoodColorType.SOLID,
    val lampRed: Int = 255,
    val lampGreen: Int = 180,
    val lampBlue: Int = 110,
    val volume: Int = 15,
    val visualizerThrottleMs: Int = 150,
    val visualizerLatencyOffsetMs: Int = 140,
    val visualizerSensitivity: Float = 1.2f,
    val visualizerMode: VisualizerMode = VisualizerMode.BEAT_PULSE,
    val audioOutputMode: AudioOutputMode = AudioOutputMode.STONE_A2DP,
    val alarmEnabled: Boolean = false,
    val alarmHour: Int = 7,
    val alarmMinute: Int = 30,
    val alarmFadeSeconds: Int = 45,
    val alarmTargetBrightness: Int = 85,
    val alarmRingtoneUri: String = "",
    val sleepMinutes: Int = 30,
    val sleepFadeSeconds: Int = 60,
    val sleepAutoDisconnect: Boolean = true,
    val nfcWelcomeEnabled: Boolean = true,
    val nfcWelcomeLight: WelcomeLightType = WelcomeLightType.FIREFLY,
    val nfcWelcomeSoundEnabled: Boolean = true,
    val themePreference: ThemePreference = ThemePreference.DARK
)

class StonePreferences(private val context: Context) {
    private object Keys {
        val LAST_MAC = stringPreferencesKey("last_device_mac")
        val LAST_NAME = stringPreferencesKey("last_device_name")
        val LAMP_ON = booleanPreferencesKey("lamp_on")
        val LAMP_BRIGHTNESS = intPreferencesKey("lamp_brightness")
        val LAMP_PATTERN = intPreferencesKey("lamp_pattern")
        val LAMP_R = intPreferencesKey("lamp_r")
        val LAMP_G = intPreferencesKey("lamp_g")
        val LAMP_B = intPreferencesKey("lamp_b")
        val VOLUME = intPreferencesKey("volume")
        val VIS_THROTTLE_MS = intPreferencesKey("vis_throttle_ms")
        val VIS_LATENCY_MS = intPreferencesKey("vis_latency_ms")
        val VIS_SENSITIVITY = floatPreferencesKey("vis_sensitivity")
        val VIS_MODE = stringPreferencesKey("vis_mode")
        val AUDIO_OUTPUT_MODE = stringPreferencesKey("audio_output_mode")
        val ALARM_ENABLED = booleanPreferencesKey("alarm_enabled")
        val ALARM_HOUR = intPreferencesKey("alarm_hour")
        val ALARM_MINUTE = intPreferencesKey("alarm_minute")
        val ALARM_FADE_SEC = intPreferencesKey("alarm_fade_sec")
        val ALARM_TARGET_BRIGHT = intPreferencesKey("alarm_target_bright")
        val ALARM_RINGTONE_URI = stringPreferencesKey("alarm_ringtone_uri")
        val SLEEP_MINUTES = intPreferencesKey("sleep_minutes")
        val SLEEP_FADE_SEC = intPreferencesKey("sleep_fade_sec")
        val SLEEP_AUTO_DISCONNECT = booleanPreferencesKey("sleep_auto_disconnect")
        val NFC_WELCOME_ENABLED = booleanPreferencesKey("nfc_welcome_enabled")
        val NFC_WELCOME_LIGHT = intPreferencesKey("nfc_welcome_light")
        val NFC_WELCOME_SOUND = booleanPreferencesKey("nfc_welcome_sound")
        val THEME_PREF = stringPreferencesKey("theme_pref")
    }

    val settingsFlow: Flow<StonePersistedSettings> = context.stoneDataStore.data.map { p ->
        StonePersistedSettings(
            lastDeviceMac = p[Keys.LAST_MAC] ?: "",
            lastDeviceName = p[Keys.LAST_NAME] ?: "SKY STONE (SL-100)",
            lampOn = p[Keys.LAMP_ON] ?: false,
            lampBrightness = p[Keys.LAMP_BRIGHTNESS] ?: 75,
            lampPattern = MoodColorType.fromWireValue(p[Keys.LAMP_PATTERN] ?: 1) ?: MoodColorType.SOLID,
            lampRed = p[Keys.LAMP_R] ?: 255,
            lampGreen = p[Keys.LAMP_G] ?: 180,
            lampBlue = p[Keys.LAMP_B] ?: 110,
            volume = p[Keys.VOLUME] ?: 15,
            visualizerThrottleMs = (p[Keys.VIS_THROTTLE_MS] ?: 150).coerceIn(120, 200),
            visualizerLatencyOffsetMs = (p[Keys.VIS_LATENCY_MS] ?: 140).coerceIn(-250, 250),
            visualizerSensitivity = (p[Keys.VIS_SENSITIVITY] ?: 1.2f).coerceIn(0.5f, 2.5f),
            visualizerMode = VisualizerMode.fromKey(p[Keys.VIS_MODE]),
            audioOutputMode = AudioOutputMode.fromKey(p[Keys.AUDIO_OUTPUT_MODE]),
            alarmEnabled = p[Keys.ALARM_ENABLED] ?: false,
            alarmHour = p[Keys.ALARM_HOUR] ?: 7,
            alarmMinute = p[Keys.ALARM_MINUTE] ?: 30,
            alarmFadeSeconds = p[Keys.ALARM_FADE_SEC] ?: 45,
            alarmTargetBrightness = p[Keys.ALARM_TARGET_BRIGHT] ?: 85,
            alarmRingtoneUri = p[Keys.ALARM_RINGTONE_URI] ?: "",
            sleepMinutes = p[Keys.SLEEP_MINUTES] ?: 30,
            sleepFadeSeconds = p[Keys.SLEEP_FADE_SEC] ?: 60,
            sleepAutoDisconnect = p[Keys.SLEEP_AUTO_DISCONNECT] ?: true,
            nfcWelcomeEnabled = p[Keys.NFC_WELCOME_ENABLED] ?: true,
            nfcWelcomeLight = WelcomeLightType.fromWireValue(p[Keys.NFC_WELCOME_LIGHT] ?: 2)
                ?: WelcomeLightType.FIREFLY,
            nfcWelcomeSoundEnabled = p[Keys.NFC_WELCOME_SOUND] ?: true,
            themePreference = runCatching {
                ThemePreference.valueOf(p[Keys.THEME_PREF] ?: ThemePreference.DARK.name)
            }.getOrDefault(ThemePreference.DARK)
        )
    }

    suspend fun saveLastDevice(mac: String, name: String) {
        context.stoneDataStore.edit {
            it[Keys.LAST_MAC] = mac
            it[Keys.LAST_NAME] = name
        }
    }

    suspend fun saveLampState(
        on: Boolean,
        brightness: Int,
        pattern: MoodColorType,
        r: Int,
        g: Int,
        b: Int
    ) {
        context.stoneDataStore.edit {
            it[Keys.LAMP_ON] = on
            it[Keys.LAMP_BRIGHTNESS] = brightness
            it[Keys.LAMP_PATTERN] = pattern.wireValue
            it[Keys.LAMP_R] = r
            it[Keys.LAMP_G] = g
            it[Keys.LAMP_B] = b
        }
    }

    suspend fun saveVolume(volume: Int) {
        context.stoneDataStore.edit { it[Keys.VOLUME] = volume }
    }

    suspend fun saveVisualizerConfig(throttleMs: Int, latencyOffsetMs: Int, sensitivity: Float) {
        context.stoneDataStore.edit {
            it[Keys.VIS_THROTTLE_MS] = throttleMs.coerceIn(120, 200)
            it[Keys.VIS_LATENCY_MS] = latencyOffsetMs.coerceIn(-250, 250)
            it[Keys.VIS_SENSITIVITY] = sensitivity.coerceIn(0.5f, 2.5f)
        }
    }

    suspend fun saveVisualizerMode(mode: VisualizerMode) {
        context.stoneDataStore.edit { it[Keys.VIS_MODE] = mode.name }
    }

    suspend fun saveAudioOutputMode(mode: AudioOutputMode) {
        context.stoneDataStore.edit { it[Keys.AUDIO_OUTPUT_MODE] = mode.name }
    }

    suspend fun saveAlarmConfig(
        enabled: Boolean,
        hour: Int,
        minute: Int,
        fadeSeconds: Int,
        targetBrightness: Int,
        ringtoneUri: String
    ) {
        context.stoneDataStore.edit {
            it[Keys.ALARM_ENABLED] = enabled
            it[Keys.ALARM_HOUR] = hour
            it[Keys.ALARM_MINUTE] = minute
            it[Keys.ALARM_FADE_SEC] = fadeSeconds
            it[Keys.ALARM_TARGET_BRIGHT] = targetBrightness
            it[Keys.ALARM_RINGTONE_URI] = ringtoneUri
        }
    }

    suspend fun saveSleepConfig(minutes: Int, fadeSeconds: Int, autoDisconnect: Boolean) {
        context.stoneDataStore.edit {
            it[Keys.SLEEP_MINUTES] = minutes
            it[Keys.SLEEP_FADE_SEC] = fadeSeconds
            it[Keys.SLEEP_AUTO_DISCONNECT] = autoDisconnect
        }
    }

    suspend fun saveNfcConfig(enabled: Boolean, light: WelcomeLightType, soundEnabled: Boolean) {
        context.stoneDataStore.edit {
            it[Keys.NFC_WELCOME_ENABLED] = enabled
            it[Keys.NFC_WELCOME_LIGHT] = light.wireValue
            it[Keys.NFC_WELCOME_SOUND] = soundEnabled
        }
    }

    suspend fun saveThemePreference(pref: ThemePreference) {
        context.stoneDataStore.edit { it[Keys.THEME_PREF] = pref.name }
    }
}

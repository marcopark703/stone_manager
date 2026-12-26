package com.pantech.stonemanager.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pantech.stonemanager.protocol.MoodColorType
import com.pantech.stonemanager.protocol.WelcomeLightType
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

    /** Never force A2DP: the STONE only runs the mood lamp and charges. */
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
    /** Level to come back to when the user unmutes, kept across app restarts. */
    val volumeRestore: Int = 8,
    val audioOutputMode: AudioOutputMode = AudioOutputMode.STONE_A2DP,
    val alarmEnabled: Boolean = false,
    val alarmHour: Int = 7,
    val alarmMinute: Int = 30,
    /** v2.1.0: sunrise ramp in seconds — 300 / 600 / 900 (5 / 10 / 15 min before the wake time). */
    val alarmFadeSeconds: Int = 600,
    val alarmTargetBrightness: Int = 100,
    val alarmRingtoneUri: String = "",
    val sleepMinutes: Int = 30,
    val sleepFadeSeconds: Int = 60,
    val sleepAutoDisconnect: Boolean = true,
    val nfcWelcomeEnabled: Boolean = true,
    val nfcWelcomeLight: WelcomeLightType = WelcomeLightType.FIREFLY,
    val nfcWelcomeSoundEnabled: Boolean = true,
    val themePreference: ThemePreference = ThemePreference.DARK,
    /** v2.2.1: six editable saved colour slots under the colour wheel (empty string = empty slot). */
    val colorSlots: List<String> = ColorSlots.DEFAULTS,
    /** v2.2.1: 귀가 자동 웰컴 — run welcome lighting when reconnected after being away 30+ min. */
    val welcomeHomeEnabled: Boolean = false,
    /** Epoch ms of the last real disconnect, kept so a reconnection after 30+ min can be detected. */
    val lastDisconnectedAtMs: Long = 0L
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
        val VOLUME_RESTORE = intPreferencesKey("volume_restore")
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
        val COLOR_SLOTS = stringPreferencesKey("color_slots")
        val WELCOME_HOME_ENABLED = booleanPreferencesKey("welcome_home_enabled")
        val LAST_DISCONNECTED_AT = longPreferencesKey("last_disconnected_at_ms")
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
            volumeRestore = p[Keys.VOLUME_RESTORE] ?: 8,
            audioOutputMode = AudioOutputMode.fromKey(p[Keys.AUDIO_OUTPUT_MODE]),
            alarmEnabled = p[Keys.ALARM_ENABLED] ?: false,
            alarmHour = p[Keys.ALARM_HOUR] ?: 7,
            alarmMinute = p[Keys.ALARM_MINUTE] ?: 30,
            alarmFadeSeconds = p[Keys.ALARM_FADE_SEC] ?: 600,
            alarmTargetBrightness = p[Keys.ALARM_TARGET_BRIGHT] ?: 100,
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
            }.getOrDefault(ThemePreference.DARK),
            colorSlots = ColorSlots.parse(p[Keys.COLOR_SLOTS]),
            welcomeHomeEnabled = p[Keys.WELCOME_HOME_ENABLED] ?: false,
            lastDisconnectedAtMs = p[Keys.LAST_DISCONNECTED_AT] ?: 0L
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

    suspend fun saveVolume(volume: Int, restoreVolume: Int = volume) {
        context.stoneDataStore.edit {
            it[Keys.VOLUME] = volume
            it[Keys.VOLUME_RESTORE] = restoreVolume.coerceIn(1, 30)
        }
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

    suspend fun saveColorSlots(slots: List<String>) {
        context.stoneDataStore.edit { it[Keys.COLOR_SLOTS] = ColorSlots.encode(slots) }
    }

    suspend fun saveWelcomeHomeEnabled(enabled: Boolean) {
        context.stoneDataStore.edit { it[Keys.WELCOME_HOME_ENABLED] = enabled }
    }

    suspend fun saveLastDisconnectedAt(epochMs: Long) {
        context.stoneDataStore.edit { it[Keys.LAST_DISCONNECTED_AT] = epochMs.coerceAtLeast(0L) }
    }
}

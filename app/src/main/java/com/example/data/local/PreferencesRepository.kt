package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.Mp3Quality
import com.example.data.model.VoiceGender
import com.example.data.model.VoiceVibe
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "suaranusa_prefs")

enum class ThemeMode(val id: String, val label: String) {
    SYSTEM("SYSTEM", "Ikuti Sistem"),
    LIGHT("LIGHT", "Terang Studio"),
    DARK("DARK", "Gelap Console");

    companion object {
        fun fromId(id: String): ThemeMode = entries.firstOrNull { it.id == id } ?: LIGHT
    }
}

data class UserPreferences(
    val offlineMode: Boolean = true,
    val defaultGender: VoiceGender = VoiceGender.FEMALE,
    val defaultVibe: VoiceVibe = VoiceVibe.NETRAL,
    val defaultSpeed: Float = 1.0f,
    val defaultPitch: Float = 1.0f,
    val mp3Quality: Mp3Quality = Mp3Quality.STANDARD,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val autoSaveToHistory: Boolean = true
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val OFFLINE_MODE = booleanPreferencesKey("offline_mode")
        val DEFAULT_GENDER = stringPreferencesKey("default_gender")
        val DEFAULT_VIBE = stringPreferencesKey("default_vibe")
        val DEFAULT_SPEED = floatPreferencesKey("default_speed")
        val DEFAULT_PITCH = floatPreferencesKey("default_pitch")
        val MP3_QUALITY = intPreferencesKey("mp3_quality_kbps")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_SAVE_HISTORY = booleanPreferencesKey("auto_save_history")
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            offlineMode = prefs[Keys.OFFLINE_MODE] ?: true,
            defaultGender = VoiceGender.fromId(prefs[Keys.DEFAULT_GENDER] ?: VoiceGender.FEMALE.id),
            defaultVibe = VoiceVibe.fromId(prefs[Keys.DEFAULT_VIBE] ?: VoiceVibe.NETRAL.id),
            defaultSpeed = prefs[Keys.DEFAULT_SPEED] ?: 1.0f,
            defaultPitch = prefs[Keys.DEFAULT_PITCH] ?: 1.0f,
            mp3Quality = Mp3Quality.fromKbps(prefs[Keys.MP3_QUALITY] ?: Mp3Quality.STANDARD.kbps),
            themeMode = ThemeMode.fromId(prefs[Keys.THEME_MODE] ?: ThemeMode.LIGHT.id),
            autoSaveToHistory = prefs[Keys.AUTO_SAVE_HISTORY] ?: true
        )
    }

    suspend fun setOfflineMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.OFFLINE_MODE] = enabled }
    }

    suspend fun setDefaultGender(gender: VoiceGender) {
        context.dataStore.edit { it[Keys.DEFAULT_GENDER] = gender.id }
    }

    suspend fun setDefaultVibe(vibe: VoiceVibe) {
        context.dataStore.edit { it[Keys.DEFAULT_VIBE] = vibe.id }
    }

    suspend fun setDefaultSpeed(speed: Float) {
        context.dataStore.edit { it[Keys.DEFAULT_SPEED] = speed.coerceIn(0.5f, 2.0f) }
    }

    suspend fun setDefaultPitch(pitch: Float) {
        context.dataStore.edit { it[Keys.DEFAULT_PITCH] = pitch.coerceIn(0.5f, 2.0f) }
    }

    suspend fun setMp3Quality(quality: Mp3Quality) {
        context.dataStore.edit { it[Keys.MP3_QUALITY] = quality.kbps }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.id }
    }

    suspend fun setAutoSaveToHistory(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SAVE_HISTORY] = enabled }
    }
}

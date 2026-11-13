package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "sigmamath_prefs")

data class UserPrefs(
    val isHindi: Boolean = false,
    val autoCollapseKeypad: Boolean = true,
    val ttsSpeechRate: Float = 1.0f
)

class UserPreferencesManager(private val context: Context) {

    private object Keys {
        val IS_HINDI = booleanPreferencesKey("is_hindi")
        val AUTO_COLLAPSE_KEYPAD = booleanPreferencesKey("auto_collapse_keypad")
        val TTS_SPEECH_RATE = floatPreferencesKey("tts_speech_rate")
    }

    val prefsFlow: Flow<UserPrefs> = context.dataStore.data.map { prefs ->
        UserPrefs(
            isHindi = prefs[Keys.IS_HINDI] ?: false,
            autoCollapseKeypad = prefs[Keys.AUTO_COLLAPSE_KEYPAD] ?: true,
            ttsSpeechRate = prefs[Keys.TTS_SPEECH_RATE] ?: 1.0f
        )
    }

    suspend fun setIsHindi(isHindi: Boolean) {
        context.dataStore.edit { it[Keys.IS_HINDI] = isHindi }
    }

    suspend fun setAutoCollapseKeypad(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_COLLAPSE_KEYPAD] = enabled }
    }

    suspend fun setTtsSpeechRate(rate: Float) {
        context.dataStore.edit { it[Keys.TTS_SPEECH_RATE] = rate.coerceIn(0.6f, 1.6f) }
    }
}

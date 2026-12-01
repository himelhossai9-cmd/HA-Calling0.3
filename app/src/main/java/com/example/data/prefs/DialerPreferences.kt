package com.example.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "ha_calling_prefs")

enum class PreferredCallLine {
    ASK_ALWAYS,
    SIM_1,
    SIM_2,
    SIP
}

data class DialerSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dialpadTones: Boolean = true,
    val dialpadHaptics: Boolean = true,
    val preferredLine: PreferredCallLine = PreferredCallLine.ASK_ALWAYS
)

class DialerPreferences(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DIALPAD_TONES = booleanPreferencesKey("dialpad_tones")
        val DIALPAD_HAPTICS = booleanPreferencesKey("dialpad_haptics")
        val PREFERRED_LINE = stringPreferencesKey("preferred_line")
    }

    val settingsFlow: Flow<DialerSettings> = context.dataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME_MODE]?.let {
            runCatching { ThemeMode.valueOf(it) }.getOrNull()
        } ?: ThemeMode.DARK
        val line = prefs[Keys.PREFERRED_LINE]?.let {
            runCatching { PreferredCallLine.valueOf(it) }.getOrNull()
        } ?: PreferredCallLine.ASK_ALWAYS

        DialerSettings(
            themeMode = theme,
            dialpadTones = prefs[Keys.DIALPAD_TONES] ?: true,
            dialpadHaptics = prefs[Keys.DIALPAD_HAPTICS] ?: true,
            preferredLine = line
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDialpadTones(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DIALPAD_TONES] = enabled }
    }

    suspend fun setDialpadHaptics(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DIALPAD_HAPTICS] = enabled }
    }

    suspend fun setPreferredLine(line: PreferredCallLine) {
        context.dataStore.edit { it[Keys.PREFERRED_LINE] = line.name }
    }
}

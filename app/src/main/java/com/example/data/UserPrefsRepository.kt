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

private val Context.lanDeckDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "landeck_prefs"
)

data class UserPreferences(
    val trackpadSensitivity: Float = 1.6f,
    val scrollSensitivity: Float = 1.2f,
    val naturalScrolling: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val keepScreenAwake: Boolean = true,
    val darkTheme: Boolean = true,
)

class UserPrefsRepository(private val context: Context) {
    private object Keys {
        val TRACKPAD_SENSITIVITY = floatPreferencesKey("trackpad_sensitivity")
        val SCROLL_SENSITIVITY = floatPreferencesKey("scroll_sensitivity")
        val NATURAL_SCROLLING = booleanPreferencesKey("natural_scrolling")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val KEEP_SCREEN_AWAKE = booleanPreferencesKey("keep_screen_awake")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
    }

    val preferences: Flow<UserPreferences> = context.lanDeckDataStore.data.map { prefs ->
        UserPreferences(
            trackpadSensitivity = prefs[Keys.TRACKPAD_SENSITIVITY] ?: 1.6f,
            scrollSensitivity = prefs[Keys.SCROLL_SENSITIVITY] ?: 1.2f,
            naturalScrolling = prefs[Keys.NATURAL_SCROLLING] ?: true,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            keepScreenAwake = prefs[Keys.KEEP_SCREEN_AWAKE] ?: true,
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
        )
    }

    suspend fun setTrackpadSensitivity(value: Float) {
        context.lanDeckDataStore.edit { it[Keys.TRACKPAD_SENSITIVITY] = value.coerceIn(0.6f, 3.2f) }
    }

    suspend fun setScrollSensitivity(value: Float) {
        context.lanDeckDataStore.edit { it[Keys.SCROLL_SENSITIVITY] = value.coerceIn(0.5f, 2.8f) }
    }

    suspend fun setNaturalScrolling(enabled: Boolean) {
        context.lanDeckDataStore.edit { it[Keys.NATURAL_SCROLLING] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.lanDeckDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setKeepScreenAwake(enabled: Boolean) {
        context.lanDeckDataStore.edit { it[Keys.KEEP_SCREEN_AWAKE] = enabled }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.lanDeckDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }
}

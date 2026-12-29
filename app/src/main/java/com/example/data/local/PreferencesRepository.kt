package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.MediaSource
import com.example.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.footageDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "footage_finder_prefs"
)

data class AppPreferences(
    val pexelsApiKey: String = "",
    val pixabayApiKey: String = "",
    val themeMode: ThemeMode = ThemeMode.LIGHT
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val PEXELS_API_KEY = stringPreferencesKey("pexels_api_key")
        val PIXABAY_API_KEY = stringPreferencesKey("pixabay_api_key")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val preferencesFlow: Flow<AppPreferences> = context.footageDataStore.data.map { prefs ->
        val rawTheme = prefs[Keys.THEME_MODE] ?: ThemeMode.LIGHT.name
        val theme = runCatching { ThemeMode.valueOf(rawTheme) }.getOrDefault(ThemeMode.LIGHT)
        AppPreferences(
            pexelsApiKey = prefs[Keys.PEXELS_API_KEY].orEmpty(),
            pixabayApiKey = prefs[Keys.PIXABAY_API_KEY].orEmpty(),
            themeMode = theme
        )
    }

    suspend fun saveApiKey(source: MediaSource, key: String) {
        val prefKey = when (source) {
            MediaSource.PEXELS -> Keys.PEXELS_API_KEY
            MediaSource.PIXABAY -> Keys.PIXABAY_API_KEY
        }
        context.footageDataStore.edit { prefs ->
            prefs[prefKey] = key.trim()
        }
    }

    suspend fun deleteApiKey(source: MediaSource) {
        val prefKey = when (source) {
            MediaSource.PEXELS -> Keys.PEXELS_API_KEY
            MediaSource.PIXABAY -> Keys.PIXABAY_API_KEY
        }
        context.footageDataStore.edit { prefs ->
            prefs.remove(prefKey)
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.footageDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }
}

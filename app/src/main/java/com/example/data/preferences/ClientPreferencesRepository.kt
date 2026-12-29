package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.clientPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "agencyos_client_prefs"
)

enum class AppLanguage(val tag: String) {
    ENGLISH("en"),
    HINDI("hi");

    companion object {
        fun fromTag(tag: String?): AppLanguage =
            entries.firstOrNull { it.tag == tag } ?: ENGLISH
    }
}

enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

data class ClientPreferences(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val apiBaseUrl: String = ""
)

class ClientPreferencesRepository(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("ui_language")
        val THEME_MODE = stringPreferencesKey("ui_theme_mode")
        val API_BASE_URL = stringPreferencesKey("api_base_url")
    }

    val preferencesFlow: Flow<ClientPreferences> =
        context.clientPrefsDataStore.data.map { prefs ->
            ClientPreferences(
                language = AppLanguage.fromTag(prefs[Keys.LANGUAGE]),
                themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE]),
                apiBaseUrl = prefs[Keys.API_BASE_URL].orEmpty()
            )
        }

    suspend fun setLanguage(language: AppLanguage) {
        context.clientPrefsDataStore.edit { it[Keys.LANGUAGE] = language.tag }
    }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        context.clientPrefsDataStore.edit { it[Keys.THEME_MODE] = themeMode.key }
    }

    suspend fun setApiBaseUrl(url: String) {
        context.clientPrefsDataStore.edit { it[Keys.API_BASE_URL] = url.trim().trimEnd('/') }
    }

    suspend fun clearApiBaseUrl() {
        context.clientPrefsDataStore.edit { it.remove(Keys.API_BASE_URL) }
    }
}

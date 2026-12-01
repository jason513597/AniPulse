package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.RemoteClientConfig
import com.example.domain.model.RemoteClientType
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "magnetpulse_prefs")

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_SYNC = booleanPreferencesKey("auto_sync")
        val WATCH_RADAR_ENABLED = booleanPreferencesKey("watch_radar_enabled")
        val REMOTE_CLIENT_TYPE = stringPreferencesKey("remote_client_type")
        val REMOTE_BASE_URL = stringPreferencesKey("remote_base_url")
        val REMOTE_USERNAME = stringPreferencesKey("remote_username")
        val REMOTE_SECRET = stringPreferencesKey("remote_secret")
        val REMOTE_SAVE_PATH = stringPreferencesKey("remote_save_path")
    }

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_MODE] ?: ThemeMode.DARK_TECH.name
        enumValues<ThemeMode>().firstOrNull { it.name == raw } ?: ThemeMode.DARK_TECH
    }

    val autoSyncEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.AUTO_SYNC] ?: true
    }

    val watchRadarEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.WATCH_RADAR_ENABLED] ?: false
    }

    val remoteClientConfig: Flow<RemoteClientConfig> = context.dataStore.data.map { prefs ->
        val rawType = prefs[Keys.REMOTE_CLIENT_TYPE] ?: RemoteClientType.NONE.name
        val type = enumValues<RemoteClientType>().firstOrNull { it.name == rawType } ?: RemoteClientType.NONE
        RemoteClientConfig(
            clientType = type,
            baseUrl = prefs[Keys.REMOTE_BASE_URL].orEmpty(),
            username = prefs[Keys.REMOTE_USERNAME].orEmpty(),
            passwordOrToken = prefs[Keys.REMOTE_SECRET].orEmpty(),
            defaultSavePath = prefs[Keys.REMOTE_SAVE_PATH].orEmpty()
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setAutoSyncEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTO_SYNC] = enabled
        }
    }

    suspend fun setWatchRadarEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.WATCH_RADAR_ENABLED] = enabled
        }
    }

    suspend fun saveRemoteClientConfig(config: RemoteClientConfig) {
        context.dataStore.edit { prefs ->
            prefs[Keys.REMOTE_CLIENT_TYPE] = config.clientType.name
            prefs[Keys.REMOTE_BASE_URL] = config.baseUrl.trim()
            prefs[Keys.REMOTE_USERNAME] = config.username.trim()
            prefs[Keys.REMOTE_SECRET] = config.passwordOrToken
            prefs[Keys.REMOTE_SAVE_PATH] = config.defaultSavePath.trim()
        }
    }
}

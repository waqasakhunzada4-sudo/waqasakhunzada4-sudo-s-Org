package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.localization.AppLanguage
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.dataStore by preferencesDataStore(name = "gst_app_preferences")

class AppPreferences(private val context: Context) {

    val languageFlow: Flow<AppLanguage> = context.dataStore.data.map { prefs ->
        AppLanguage.fromCode(prefs[KEY_LANGUAGE])
    }

    val themeModeFlow: Flow<AppThemeMode> = context.dataStore.data.map { prefs ->
        AppThemeMode.fromKey(prefs[KEY_THEME_MODE])
    }

    val lastSyncAtFlow: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[KEY_LAST_SYNC_AT] ?: 0L
    }

    val demoModeFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_DEMO_MODE] ?: false
    }

    val serverClockOffsetFlow: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[KEY_SERVER_CLOCK_OFFSET_MS] ?: 0L
    }

    suspend fun setLanguage(lang: AppLanguage) {
        context.dataStore.edit { it[KEY_LANGUAGE] = lang.code }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[KEY_THEME_MODE] = mode.storageKey }
    }

    suspend fun setLastSyncAt(epochMillis: Long) {
        context.dataStore.edit { it[KEY_LAST_SYNC_AT] = epochMillis }
    }

    suspend fun setDemoMode(enabled: Boolean) {
        context.dataStore.edit { it[KEY_DEMO_MODE] = enabled }
    }

    suspend fun getServerClockOffsetMs(): Long =
        context.dataStore.data.map { it[KEY_SERVER_CLOCK_OFFSET_MS] ?: 0L }.first()

    suspend fun setServerClockOffsetMs(offsetMs: Long) {
        context.dataStore.edit { it[KEY_SERVER_CLOCK_OFFSET_MS] = offsetMs }
    }

    suspend fun getOrCreateDeviceId(): String {
        val current = context.dataStore.data.map { it[KEY_DEVICE_ID] }.first()
        if (!current.isNullOrBlank()) return current
        val created = "android-${UUID.randomUUID().toString().take(8)}"
        context.dataStore.edit { it[KEY_DEVICE_ID] = created }
        return created
    }

    suspend fun syncBackendUrlIfChanged(currentUrl: String): Boolean {
        val normalized = currentUrl.trim().trimEnd('/')
        val previous = context.dataStore.data.map { it[KEY_BACKEND_URL] }.first()?.trim()?.trimEnd('/')
        if (previous == normalized) return false
        context.dataStore.edit {
            it[KEY_BACKEND_URL] = normalized
            it[KEY_LAST_SYNC_AT] = 0L
        }
        return true
    }

    companion object {
        private val KEY_LANGUAGE = stringPreferencesKey("language_code")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_LAST_SYNC_AT = longPreferencesKey("last_sync_at")
        private val KEY_DEMO_MODE = booleanPreferencesKey("demo_mode_enabled")
        private val KEY_DEVICE_ID = stringPreferencesKey("device_id")
        private val KEY_BACKEND_URL = stringPreferencesKey("supabase_backend_url")
        private val KEY_SERVER_CLOCK_OFFSET_MS = longPreferencesKey("server_clock_offset_ms")
    }
}

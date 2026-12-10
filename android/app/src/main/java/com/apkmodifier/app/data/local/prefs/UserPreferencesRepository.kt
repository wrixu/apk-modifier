package com.apkmodifier.app.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.apkmodifier.app.BuildConfig
import com.apkmodifier.app.core.localization.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.userPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "apk_modifier_settings"
)

enum class AppThemeMode {
    DARK,
    LIGHT,
    SYSTEM
}

data class UserPreferences(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val offlineModeForced: Boolean = false,
    val apiBaseUrl: String = BuildConfig.API_BASE_URL,
    val lastSyncEpochMs: Long = 0L,
    val catalogVersion: String = "offline-seed",
    val selectedApkId: String? = null
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language_tag")
        val OFFLINE_MODE = booleanPreferencesKey("offline_mode_forced")
        val API_BASE_URL = stringPreferencesKey("api_base_url")
        val LAST_SYNC_EPOCH_MS = longPreferencesKey("last_sync_epoch_ms")
        val CATALOG_VERSION = stringPreferencesKey("catalog_version")
        val SELECTED_APK_ID = stringPreferencesKey("selected_apk_id")
    }

    val preferencesFlow: Flow<UserPreferences> = context.userPrefsDataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME_MODE]?.let { name ->
            AppThemeMode.entries.firstOrNull { it.name == name }
        } ?: AppThemeMode.DARK

        val lang = AppLanguage.fromTag(prefs[Keys.LANGUAGE])
        val offlineMode = prefs[Keys.OFFLINE_MODE] ?: false
        val apiUrl = prefs[Keys.API_BASE_URL]?.takeIf { isValidHttpsUrl(it) }
            ?: BuildConfig.API_BASE_URL
        val lastSync = prefs[Keys.LAST_SYNC_EPOCH_MS] ?: 0L
        val catalogVersion = prefs[Keys.CATALOG_VERSION] ?: "offline-seed"
        val selectedApkId = prefs[Keys.SELECTED_APK_ID]?.takeIf { it.isNotBlank() }

        UserPreferences(
            themeMode = theme,
            language = lang,
            offlineModeForced = offlineMode,
            apiBaseUrl = apiUrl,
            lastSyncEpochMs = lastSync,
            catalogVersion = catalogVersion,
            selectedApkId = selectedApkId
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.userPrefsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.userPrefsDataStore.edit { it[Keys.LANGUAGE] = language.tag }
    }

    suspend fun setOfflineModeForced(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.OFFLINE_MODE] = enabled }
    }

    suspend fun setApiBaseUrl(url: String): Boolean {
        val normalized = normalizeUrl(url)
        if (!isValidHttpsUrl(normalized)) return false
        context.userPrefsDataStore.edit { it[Keys.API_BASE_URL] = normalized }
        return true
    }

    suspend fun resetApiBaseUrl() {
        context.userPrefsDataStore.edit { it[Keys.API_BASE_URL] = BuildConfig.API_BASE_URL }
    }

    suspend fun recordCatalogSync(catalogVersion: String, epochMs: Long) {
        context.userPrefsDataStore.edit {
            it[Keys.CATALOG_VERSION] = catalogVersion
            it[Keys.LAST_SYNC_EPOCH_MS] = epochMs
        }
    }

    suspend fun setSelectedApkId(id: String?) {
        context.userPrefsDataStore.edit {
            if (id.isNullOrBlank()) it.remove(Keys.SELECTED_APK_ID)
            else it[Keys.SELECTED_APK_ID] = id
        }
    }

    companion object {
        fun normalizeUrl(raw: String): String {
            val trimmed = raw.trim()
            return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
        }

        fun isValidHttpsUrl(url: String): Boolean {
            return url.startsWith("https://", ignoreCase = true) && url.length > 10 && !url.contains(" ")
        }
    }
}

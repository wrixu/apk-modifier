package com.apkmodifier.app.ui.screens.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.apkmodifier.app.core.localization.AppLanguage
import com.apkmodifier.app.core.localization.LocaleManager
import com.apkmodifier.app.core.network.NetworkMonitor
import com.apkmodifier.app.core.security.SafeFileHandler
import com.apkmodifier.app.core.updater.AppUpdateManager
import com.apkmodifier.app.core.updater.AppUpdateStatus
import com.apkmodifier.app.core.updater.InstallLaunchResult
import com.apkmodifier.app.data.local.prefs.AppThemeMode
import com.apkmodifier.app.data.local.prefs.UserPreferences
import com.apkmodifier.app.data.local.prefs.UserPreferencesRepository
import com.apkmodifier.app.data.repository.ApkRepository
import com.apkmodifier.app.data.repository.CatalogSyncResult
import com.apkmodifier.app.data.repository.ModificationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class StorageStats(
    val tempBytes: Long = 0L,
    val recipesBytes: Long = 0L,
    val downloadedRecipeCount: Int = 0
)

data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val isConnected: Boolean = true,
    val storage: StorageStats = StorageStats(),
    val isSyncing: Boolean = false,
    val feedbackMessage: String? = null,
    val updateStatus: AppUpdateStatus = AppUpdateStatus.Idle
)

private data class SettingsInternal(
    val tempBytes: Long = 0L,
    val recipesBytes: Long = 0L,
    val isSyncing: Boolean = false,
    val feedbackMessage: String? = null
)

class SettingsViewModel(
    private val prefsRepository: UserPreferencesRepository,
    private val modificationRepository: ModificationRepository,
    private val apkRepository: ApkRepository,
    private val safeFileHandler: SafeFileHandler,
    networkMonitor: NetworkMonitor,
    private val appUpdateManager: AppUpdateManager
) : ViewModel() {

    private val internal = MutableStateFlow(SettingsInternal())

    val uiState: StateFlow<SettingsUiState> = combine(
        prefsRepository.preferencesFlow,
        networkMonitor.isConnected,
        modificationRepository.downloadedOfflineCount,
        appUpdateManager.status,
        internal
    ) { prefs, connected, offlineCount, updateStatus, intState ->
        SettingsUiState(
            preferences = prefs,
            isConnected = connected,
            storage = StorageStats(
                tempBytes = intState.tempBytes,
                recipesBytes = intState.recipesBytes,
                downloadedRecipeCount = offlineCount
            ),
            isSyncing = intState.isSyncing,
            feedbackMessage = intState.feedbackMessage,
            updateStatus = updateStatus
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    init {
        refreshStorageStats()
    }

    fun refreshStorageStats() {
        val tempSize = safeFileHandler.computeDirectorySizeBytes(safeFileHandler.processingTempDir) +
            safeFileHandler.computeDirectorySizeBytes(safeFileHandler.sharedReportsDir) +
            safeFileHandler.computeDirectorySizeBytes(safeFileHandler.importsDir) +
            safeFileHandler.computeDirectorySizeBytes(safeFileHandler.updatesDir)
        val recipesSize = safeFileHandler.computeDirectorySizeBytes(safeFileHandler.recipesDir)
        internal.update { it.copy(tempBytes = tempSize, recipesBytes = recipesSize) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            prefsRepository.setLanguage(language)
            LocaleManager.applyLanguage(language)
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            prefsRepository.setThemeMode(mode)
        }
    }

    fun setOfflineModeForced(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setOfflineModeForced(enabled)
        }
    }

    fun updateApiUrl(rawUrl: String, invalidMessage: String, savedMessage: String) {
        viewModelScope.launch {
            val ok = prefsRepository.setApiBaseUrl(rawUrl)
            internal.update {
                it.copy(feedbackMessage = if (ok) savedMessage else invalidMessage)
            }
        }
    }

    fun resetApiUrl(savedMessage: String) {
        viewModelScope.launch {
            prefsRepository.resetApiBaseUrl()
            internal.update { it.copy(feedbackMessage = savedMessage) }
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            internal.update { it.copy(isSyncing = true) }
            val msg = when (val res = modificationRepository.syncCatalog()) {
                is CatalogSyncResult.Synced -> "Synced ${res.totalCount} modifications (${res.catalogVersion})"
                CatalogSyncResult.SkippedOffline -> "Offline mode is active"
                is CatalogSyncResult.Failed -> res.message
            }
            internal.update { it.copy(isSyncing = false, feedbackMessage = msg) }
        }
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            appUpdateManager.checkForUpdates(manual = true)
        }
    }

    fun downloadUpdate() {
        viewModelScope.launch {
            appUpdateManager.downloadUpdate()
            refreshStorageStats()
        }
    }

    fun installUpdate(context: Context, apkFile: File, permissionRequiredMessage: String) {
        when (val result = appUpdateManager.launchInstaller(context, apkFile)) {
            InstallLaunchResult.LaunchedInstaller -> Unit
            InstallLaunchResult.NeedsInstallPermission -> {
                internal.update { it.copy(feedbackMessage = permissionRequiredMessage) }
            }
            is InstallLaunchResult.Failed -> {
                internal.update { it.copy(feedbackMessage = result.message) }
            }
        }
    }

    fun clearTempFiles(clearedMessage: String) {
        viewModelScope.launch {
            val activePath = apkRepository.selectedApk.value?.localFilePath
            safeFileHandler.clearTempWorkspace(activePath)
            refreshStorageStats()
            internal.update { it.copy(feedbackMessage = clearedMessage) }
        }
    }

    fun clearRecipeCache(clearedMessage: String) {
        viewModelScope.launch {
            modificationRepository.clearOfflineRecipeCache()
            refreshStorageStats()
            internal.update { it.copy(feedbackMessage = clearedMessage) }
        }
    }

    fun clearFeedback() {
        internal.update { it.copy(feedbackMessage = null) }
    }
}

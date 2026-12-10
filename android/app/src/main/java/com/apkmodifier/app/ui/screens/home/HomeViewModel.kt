package com.apkmodifier.app.ui.screens.home

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.apkmodifier.app.core.network.NetworkMonitor
import com.apkmodifier.app.core.updater.AppUpdateManager
import com.apkmodifier.app.core.updater.AppUpdateStatus
import com.apkmodifier.app.core.updater.InstallLaunchResult
import com.apkmodifier.app.data.local.prefs.UserPreferences
import com.apkmodifier.app.data.local.prefs.UserPreferencesRepository
import com.apkmodifier.app.data.repository.ApkRepository
import com.apkmodifier.app.data.repository.CachedModificationItem
import com.apkmodifier.app.data.repository.CatalogSyncResult
import com.apkmodifier.app.data.repository.ModificationRepository
import com.apkmodifier.app.engine.interfaces.CompatibilityChecker
import com.apkmodifier.app.engine.model.ApkAnalysisResult
import com.apkmodifier.app.engine.model.CompatibilityStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class FeaturedModUiModel(
    val item: CachedModificationItem,
    val compatibility: CompatibilityStatus
)

data class HomeUiState(
    val selectedApk: ApkAnalysisResult? = null,
    val recentApks: List<ApkAnalysisResult> = emptyList(),
    val featuredMods: List<FeaturedModUiModel> = emptyList(),
    val isImportingApk: Boolean = false,
    val isSyncingCatalog: Boolean = false,
    val isOffline: Boolean = false,
    val offlineModeForced: Boolean = false,
    val importError: String? = null,
    val syncError: String? = null,
    val updateStatus: AppUpdateStatus = AppUpdateStatus.Idle,
    val updateMessage: String? = null
)

private data class HomeInternalState(
    val isImportingApk: Boolean = false,
    val isSyncingCatalog: Boolean = false,
    val importError: String? = null,
    val syncError: String? = null,
    val updateMessage: String? = null
)

class HomeViewModel(
    private val apkRepository: ApkRepository,
    private val modificationRepository: ModificationRepository,
    private val prefsRepository: UserPreferencesRepository,
    networkMonitor: NetworkMonitor,
    private val compatibilityChecker: CompatibilityChecker,
    private val appUpdateManager: AppUpdateManager
) : ViewModel() {

    private val internalState = MutableStateFlow(HomeInternalState())

    val uiState: StateFlow<HomeUiState> = combine(
        apkRepository.selectedApk,
        apkRepository.recentApks,
        modificationRepository.featuredModifications,
        prefsRepository.preferencesFlow,
        networkMonitor.isConnected,
        appUpdateManager.status,
        internalState
    ) { values ->
        val selectedApk = values[0] as ApkAnalysisResult?
        @Suppress("UNCHECKED_CAST")
        val recentApks = values[1] as List<ApkAnalysisResult>
        @Suppress("UNCHECKED_CAST")
        val featured = values[2] as List<CachedModificationItem>
        val prefs = values[3] as UserPreferences
        val connected = values[4] as Boolean
        val updateStatus = values[5] as AppUpdateStatus
        val internal = values[6] as HomeInternalState

        val featuredModels = featured.map { item ->
            val compat = compatibilityChecker.evaluate(selectedApk, item.metadata.compatibility).status
            FeaturedModUiModel(item = item, compatibility = compat)
        }

        HomeUiState(
            selectedApk = selectedApk,
            recentApks = recentApks,
            featuredMods = featuredModels,
            isImportingApk = internal.isImportingApk,
            isSyncingCatalog = internal.isSyncingCatalog,
            isOffline = prefs.offlineModeForced || !connected,
            offlineModeForced = prefs.offlineModeForced,
            importError = internal.importError,
            syncError = internal.syncError,
            updateStatus = updateStatus,
            updateMessage = internal.updateMessage
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        syncCatalog()
        viewModelScope.launch {
            appUpdateManager.checkForUpdates(manual = false)
        }
    }

    fun syncCatalog() {
        viewModelScope.launch {
            internalState.update { it.copy(isSyncingCatalog = true, syncError = null) }
            when (val result = modificationRepository.syncCatalog()) {
                is CatalogSyncResult.Synced -> {
                    internalState.update { it.copy(isSyncingCatalog = false, syncError = null) }
                }
                CatalogSyncResult.SkippedOffline -> {
                    internalState.update { it.copy(isSyncingCatalog = false, syncError = null) }
                }
                is CatalogSyncResult.Failed -> {
                    internalState.update { it.copy(isSyncingCatalog = false, syncError = result.message) }
                }
            }
            appUpdateManager.checkForUpdates(manual = false)
        }
    }

    fun downloadAppUpdate() {
        viewModelScope.launch {
            appUpdateManager.downloadUpdate()
        }
    }

    fun installAppUpdate(context: Context, apkFile: File, permissionRequiredMessage: String) {
        when (val result = appUpdateManager.launchInstaller(context, apkFile)) {
            InstallLaunchResult.LaunchedInstaller -> Unit
            InstallLaunchResult.NeedsInstallPermission -> {
                internalState.update { it.copy(updateMessage = permissionRequiredMessage) }
            }
            is InstallLaunchResult.Failed -> {
                internalState.update { it.copy(updateMessage = result.message) }
            }
        }
    }

    fun clearUpdateMessage() {
        internalState.update { it.copy(updateMessage = null) }
    }

    fun onApkUriPicked(uri: Uri) {
        viewModelScope.launch {
            internalState.update { it.copy(isImportingApk = true, importError = null) }
            val result = apkRepository.importAndAnalyzeSafUri(uri)
            result.onSuccess {
                internalState.update { it.copy(isImportingApk = false, importError = null) }
            }.onFailure { err ->
                internalState.update {
                    it.copy(
                        isImportingApk = false,
                        importError = err.message ?: "Failed to import APK file."
                    )
                }
            }
        }
    }

    fun selectRecentApk(id: String) {
        viewModelScope.launch {
            apkRepository.selectRecentApk(id)
        }
    }

    fun deleteRecentApk(id: String) {
        viewModelScope.launch {
            apkRepository.deleteRecentApk(id)
        }
    }

    fun dismissImportError() {
        internalState.update { it.copy(importError = null) }
    }
}

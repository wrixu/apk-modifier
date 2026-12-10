package com.apkmodifier.app.ui.screens.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.apkmodifier.app.core.network.NetworkMonitor
import com.apkmodifier.app.data.local.prefs.UserPreferencesRepository
import com.apkmodifier.app.data.repository.ApkRepository
import com.apkmodifier.app.data.repository.CachedModificationItem
import com.apkmodifier.app.data.repository.CatalogSyncResult
import com.apkmodifier.app.data.repository.ModificationRepository
import com.apkmodifier.app.engine.interfaces.CompatibilityChecker
import com.apkmodifier.app.engine.model.CompatibilityStatus
import com.apkmodifier.app.engine.model.ModificationCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryModItemUi(
    val item: CachedModificationItem,
    val compatibility: CompatibilityStatus
)

data class LibraryUiState(
    val query: String = "",
    val selectedCategory: ModificationCategory? = null,
    val compatibleOnly: Boolean = false,
    val hasActiveApk: Boolean = false,
    val activeApkLabel: String? = null,
    val items: List<LibraryModItemUi> = emptyList(),
    val isSyncing: Boolean = false,
    val isOffline: Boolean = false,
    val syncError: String? = null
)

private data class LibraryFilters(
    val query: String = "",
    val selectedCategory: ModificationCategory? = null,
    val compatibleOnly: Boolean = false,
    val isSyncing: Boolean = false,
    val syncError: String? = null
)

class LibraryViewModel(
    private val modificationRepository: ModificationRepository,
    apkRepository: ApkRepository,
    prefsRepository: UserPreferencesRepository,
    networkMonitor: NetworkMonitor,
    private val compatibilityChecker: CompatibilityChecker
) : ViewModel() {

    private val filters = MutableStateFlow(LibraryFilters())

    val uiState: StateFlow<LibraryUiState> = combine(
        modificationRepository.modifications,
        apkRepository.selectedApk,
        prefsRepository.preferencesFlow,
        networkMonitor.isConnected,
        filters
    ) { rawMods, selectedApk, prefs, connected, filter ->
        @Suppress("UNCHECKED_CAST")
        val mods = rawMods
        val apk = selectedApk
        val preferences = prefs

        val evaluated = mods.map { item ->
            val compat = compatibilityChecker.evaluate(apk, item.metadata.compatibility).status
            LibraryModItemUi(item = item, compatibility = compat)
        }

        val q = filter.query.trim().lowercase()
        val filtered = evaluated.filter { entry ->
            val meta = entry.item.metadata
            val matchesCategory = filter.selectedCategory == null || meta.category == filter.selectedCategory
            val matchesQuery = q.isBlank() ||
                meta.title.lowercase().contains(q) ||
                meta.summary.lowercase().contains(q) ||
                meta.tags.any { it.lowercase().contains(q) } ||
                meta.compatibility.targetPackages.any { it.lowercase().contains(q) }
            val matchesCompat = !filter.compatibleOnly ||
                apk == null ||
                entry.compatibility == CompatibilityStatus.COMPATIBLE ||
                entry.compatibility == CompatibilityStatus.PARTIALLY_COMPATIBLE
            matchesCategory && matchesQuery && matchesCompat
        }

        LibraryUiState(
            query = filter.query,
            selectedCategory = filter.selectedCategory,
            compatibleOnly = filter.compatibleOnly,
            hasActiveApk = apk != null,
            activeApkLabel = apk?.appLabel ?: apk?.fileName,
            items = filtered,
            isSyncing = filter.isSyncing,
            isOffline = preferences.offlineModeForced || !connected,
            syncError = filter.syncError
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    fun setInitialCompatibleOnly(compatibleOnly: Boolean) {
        if (compatibleOnly) {
            filters.update { it.copy(compatibleOnly = true) }
        }
    }

    fun onQueryChanged(q: String) {
        filters.update { it.copy(query = q) }
    }

    fun onCategorySelected(category: ModificationCategory?) {
        filters.update { it.copy(selectedCategory = category) }
    }

    fun onToggleCompatibleOnly() {
        filters.update { it.copy(compatibleOnly = !it.compatibleOnly) }
    }

    fun syncCatalog() {
        viewModelScope.launch {
            filters.update { it.copy(isSyncing = true, syncError = null) }
            when (val res = modificationRepository.syncCatalog()) {
                is CatalogSyncResult.Synced -> filters.update { it.copy(isSyncing = false, syncError = null) }
                CatalogSyncResult.SkippedOffline -> filters.update { it.copy(isSyncing = false, syncError = null) }
                is CatalogSyncResult.Failed -> filters.update { it.copy(isSyncing = false, syncError = res.message) }
            }
        }
    }
}

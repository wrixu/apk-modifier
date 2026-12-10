package com.apkmodifier.app.ui.screens.details

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.apkmodifier.app.data.repository.ApkRepository
import com.apkmodifier.app.data.repository.CachedModificationItem
import com.apkmodifier.app.data.repository.ModificationRepository
import com.apkmodifier.app.engine.interfaces.CompatibilityChecker
import com.apkmodifier.app.engine.model.ApkAnalysisResult
import com.apkmodifier.app.engine.model.CompatibilityReport
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DetailsUiState(
    val item: CachedModificationItem? = null,
    val activeApk: ApkAnalysisResult? = null,
    val compatibilityReport: CompatibilityReport? = null,
    val isDownloadingRecipe: Boolean = false,
    val isSelectingApk: Boolean = false,
    val actionError: String? = null
)

private data class DetailsInternal(
    val isDownloadingRecipe: Boolean = false,
    val isSelectingApk: Boolean = false,
    val actionError: String? = null
)

class ModificationDetailsViewModel(
    private val modificationRepository: ModificationRepository,
    private val apkRepository: ApkRepository,
    private val compatibilityChecker: CompatibilityChecker
) : ViewModel() {

    private val modificationIdFlow = MutableStateFlow<String?>(null)
    private val internal = MutableStateFlow(DetailsInternal())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val itemFlow = modificationIdFlow.flatMapLatest { id ->
        if (id.isNullOrBlank()) flowOf(null)
        else modificationRepository.observeModification(id)
    }

    val uiState: StateFlow<DetailsUiState> = combine(
        itemFlow,
        apkRepository.selectedApk,
        internal
    ) { item, apk, intState ->
        val report = item?.let { compatibilityChecker.evaluate(apk, it.metadata.compatibility) }
        DetailsUiState(
            item = item,
            activeApk = apk,
            compatibilityReport = report,
            isDownloadingRecipe = intState.isDownloadingRecipe,
            isSelectingApk = intState.isSelectingApk,
            actionError = intState.actionError
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailsUiState())

    fun load(modificationId: String) {
        modificationIdFlow.value = modificationId
    }

    fun downloadForOffline() {
        val id = modificationIdFlow.value ?: return
        viewModelScope.launch {
            internal.update { it.copy(isDownloadingRecipe = true, actionError = null) }
            modificationRepository.downloadRecipeForOffline(id)
                .onSuccess {
                    internal.update { it.copy(isDownloadingRecipe = false, actionError = null) }
                }
                .onFailure { err ->
                    internal.update {
                        it.copy(
                            isDownloadingRecipe = false,
                            actionError = err.message ?: "Failed to cache recipe offline."
                        )
                    }
                }
        }
    }

    fun onApkPicked(uri: Uri) {
        viewModelScope.launch {
            internal.update { it.copy(isSelectingApk = true, actionError = null) }
            apkRepository.importAndAnalyzeSafUri(uri)
                .onSuccess {
                    internal.update { it.copy(isSelectingApk = false, actionError = null) }
                }
                .onFailure { err ->
                    internal.update {
                        it.copy(
                            isSelectingApk = false,
                            actionError = err.message ?: "Failed to inspect selected APK."
                        )
                    }
                }
        }
    }

    fun clearError() {
        internal.update { it.copy(actionError = null) }
    }
}

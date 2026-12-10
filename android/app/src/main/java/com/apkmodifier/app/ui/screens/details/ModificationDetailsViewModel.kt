package com.apkmodifier.app.ui.screens.details

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.apkmodifier.app.core.security.SafeFileHandler
import com.apkmodifier.app.data.repository.ApkRepository
import com.apkmodifier.app.data.repository.CachedModificationItem
import com.apkmodifier.app.data.repository.ModificationRepository
import com.apkmodifier.app.data.repository.ProcessingRepository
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
import java.io.File

data class DetailsUiState(
    val item: CachedModificationItem? = null,
    val activeApk: ApkAnalysisResult? = null,
    val compatibilityReport: CompatibilityReport? = null,
    val parameterValues: Map<String, String> = emptyMap(),
    val selectedAssetNames: Map<String, String> = emptyMap(),
    val isDownloadingRecipe: Boolean = false,
    val isSelectingApk: Boolean = false,
    val actionError: String? = null
)

private data class DetailsInternal(
    val isDownloadingRecipe: Boolean = false,
    val isSelectingApk: Boolean = false,
    val actionError: String? = null,
    val parameterValues: Map<String, String> = emptyMap(),
    val selectedAssetFiles: Map<String, File> = emptyMap(),
    val selectedAssetNames: Map<String, String> = emptyMap()
)

class ModificationDetailsViewModel(
    private val modificationRepository: ModificationRepository,
    private val apkRepository: ApkRepository,
    private val processingRepository: ProcessingRepository,
    private val safeFileHandler: SafeFileHandler,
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
        val paramSpecs = item?.cachedRecipe?.parameters?.takeIf { it.isNotEmpty() }
            ?: item?.metadata?.parameters.orEmpty()
        val effectiveParams = buildMap {
            paramSpecs.forEach { spec ->
                put(spec.key, intState.parameterValues[spec.key] ?: spec.defaultValue)
            }
        }
        DetailsUiState(
            item = item,
            activeApk = apk,
            compatibilityReport = report,
            parameterValues = effectiveParams,
            selectedAssetNames = intState.selectedAssetNames,
            isDownloadingRecipe = intState.isDownloadingRecipe,
            isSelectingApk = intState.isSelectingApk,
            actionError = intState.actionError
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailsUiState())

    fun load(modificationId: String) {
        if (modificationIdFlow.value != modificationId) {
            modificationIdFlow.value = modificationId
            internal.update {
                it.copy(
                    parameterValues = emptyMap(),
                    selectedAssetFiles = emptyMap(),
                    selectedAssetNames = emptyMap(),
                    actionError = null
                )
            }
        }
    }

    fun updateParameter(key: String, value: String) {
        internal.update { state ->
            state.copy(parameterValues = state.parameterValues + (key to value))
        }
    }

    fun onAssetImagePicked(paramKey: String, uri: Uri) {
        viewModelScope.launch {
            safeFileHandler.importImageAssetFromUri(uri, paramKey)
                .onSuccess { imported ->
                    internal.update { state ->
                        state.copy(
                            selectedAssetFiles = state.selectedAssetFiles + (paramKey to imported.file),
                            selectedAssetNames = state.selectedAssetNames + (paramKey to imported.originalDisplayName),
                            actionError = null
                        )
                    }
                }
                .onFailure { err ->
                    internal.update {
                        it.copy(actionError = err.message ?: "Failed to load selected image.")
                    }
                }
        }
    }

    fun clearAssetImage(paramKey: String) {
        internal.update { state ->
            state.copy(
                selectedAssetFiles = state.selectedAssetFiles - paramKey,
                selectedAssetNames = state.selectedAssetNames - paramKey
            )
        }
    }

    fun prepareForProcessing(): Boolean {
        val current = uiState.value
        val item = current.item ?: return false
        val paramSpecs = item.cachedRecipe?.parameters?.takeIf { it.isNotEmpty() }
            ?: item.metadata.parameters

        val missingRequired = paramSpecs.firstOrNull { spec ->
            spec.required && current.parameterValues[spec.key].isNullOrBlank()
        }
        if (missingRequired != null) {
            internal.update {
                it.copy(actionError = "Please enter '${missingRequired.label}' before continuing.")
            }
            return false
        }

        processingRepository.prepareRunConfiguration(
            modificationId = item.metadata.id,
            userParameters = current.parameterValues,
            userAssetFiles = internal.value.selectedAssetFiles
        )
        return true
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

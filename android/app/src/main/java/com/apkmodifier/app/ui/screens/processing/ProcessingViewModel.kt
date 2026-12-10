package com.apkmodifier.app.ui.screens.processing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.apkmodifier.app.data.repository.ActiveProcessingState
import com.apkmodifier.app.data.repository.ApkRepository
import com.apkmodifier.app.data.repository.ModificationRepository
import com.apkmodifier.app.data.repository.ProcessingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ProcessingUiState(
    val processing: ActiveProcessingState = ActiveProcessingState(),
    val startupError: String? = null
)

class ProcessingViewModel(
    private val modificationRepository: ModificationRepository,
    private val apkRepository: ApkRepository,
    private val processingRepository: ProcessingRepository
) : ViewModel() {

    private val startupError = MutableStateFlow<String?>(null)
    private var launchedForModId: String? = null

    val uiState: StateFlow<ProcessingUiState> = combine(
        processingRepository.activeState,
        startupError
    ) { active, err ->
        ProcessingUiState(processing = active, startupError = err)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProcessingUiState())

    fun startIfNeeded(modificationId: String) {
        if (launchedForModId == modificationId &&
            (uiState.value.processing.isRunning || uiState.value.processing.finalResult != null)
        ) {
            return
        }
        launchedForModId = modificationId
        launchPipeline(modificationId)
    }

    fun retry(modificationId: String) {
        launchedForModId = modificationId
        launchPipeline(modificationId)
    }

    private fun launchPipeline(modificationId: String) {
        viewModelScope.launch {
            startupError.value = null
            val apk = apkRepository.selectedApk.value
            if (apk == null) {
                startupError.value = "No active APK selected. Please pick an APK first."
                return@launch
            }
            val item = modificationRepository.observeModification(modificationId).first()
            if (item == null) {
                startupError.value = "Modification metadata not found in local cache."
                return@launch
            }
            val recipe = modificationRepository.getOrFetchRecipe(modificationId).getOrElse { ex ->
                startupError.value = ex.message ?: "Failed to load validated modification recipe."
                return@launch
            }
            val (userParams, userAssets) = processingRepository.getRunConfiguration(modificationId)
            processingRepository.startProcessing(
                apk = apk,
                modification = item.metadata,
                recipe = recipe,
                userParameters = userParams,
                userAssetFiles = userAssets
            )
        }
    }

    fun cancelRun() {
        processingRepository.cancelActiveRun()
    }
}

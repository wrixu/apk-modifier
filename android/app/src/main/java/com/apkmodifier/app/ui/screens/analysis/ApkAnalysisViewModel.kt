package com.apkmodifier.app.ui.screens.analysis

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.apkmodifier.app.data.repository.ApkRepository
import com.apkmodifier.app.engine.model.ApkAnalysisResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ApkAnalysisUiState(
    val analysis: ApkAnalysisResult? = null,
    val isBusy: Boolean = false,
    val error: String? = null
)

class ApkAnalysisViewModel(
    private val apkRepository: ApkRepository
) : ViewModel() {

    private val busy = MutableStateFlow(false)
    private val error = MutableStateFlow<String?>(null)

    val uiState: StateFlow<ApkAnalysisUiState> = combine(
        apkRepository.selectedApk,
        busy,
        error
    ) { apk, isBusy, err ->
        ApkAnalysisUiState(
            analysis = apk,
            isBusy = isBusy,
            error = err
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ApkAnalysisUiState())

    fun onPickApkUri(uri: Uri) {
        viewModelScope.launch {
            busy.value = true
            error.value = null
            apkRepository.importAndAnalyzeSafUri(uri)
                .onFailure { ex -> error.value = ex.message ?: "Failed to analyze APK." }
            busy.value = false
        }
    }

    fun reanalyze() {
        val current = uiState.value.analysis ?: return
        viewModelScope.launch {
            busy.value = true
            error.value = null
            apkRepository.reanalyzeApk(current)
                .onFailure { ex -> error.value = ex.message ?: "Re-analysis failed." }
            busy.value = false
        }
    }
}

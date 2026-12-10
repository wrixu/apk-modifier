package com.apkmodifier.app.ui.screens.results

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.apkmodifier.app.BuildConfig
import com.apkmodifier.app.core.security.SafeFileHandler
import com.apkmodifier.app.data.repository.ProcessingRepository
import com.apkmodifier.app.engine.model.PatchExecutionResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class ResultsUiState(
    val selectedResult: PatchExecutionResult? = null,
    val history: List<PatchExecutionResult> = emptyList(),
    val statusMessage: String? = null
)

class ResultsViewModel(
    private val processingRepository: ProcessingRepository,
    private val safeFileHandler: SafeFileHandler
) : ViewModel() {

    private val selectedRunId = MutableStateFlow<String?>(null)
    private val statusMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<ResultsUiState> = combine(
        processingRepository.history,
        selectedRunId,
        statusMessage
    ) { history, runId, message ->
        val selected = if (!runId.isNullOrBlank()) {
            history.firstOrNull { it.runId == runId } ?: history.firstOrNull()
        } else {
            history.firstOrNull()
        }
        ResultsUiState(
            selectedResult = selected,
            history = history,
            statusMessage = message
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ResultsUiState())

    fun selectRun(runId: String?) {
        if (!runId.isNullOrBlank()) {
            selectedRunId.value = runId
        }
    }

    fun exportSimulationReportToUri(targetUri: Uri, result: PatchExecutionResult, successText: String) {
        viewModelScope.launch {
            val jsonText = processingRepository.exportResultReportJson(result)
            safeFileHandler.writeBytesToSafUri(jsonText.toByteArray(Charsets.UTF_8), targetUri)
                .onSuccess { statusMessage.value = successText }
                .onFailure { ex -> statusMessage.value = ex.message }
        }
    }

    fun exportOutputApkToUri(targetUri: Uri, result: PatchExecutionResult.Success, successText: String) {
        viewModelScope.launch {
            safeFileHandler.copyFileToSafUri(File(result.outputApkPath), targetUri)
                .onSuccess { statusMessage.value = successText }
                .onFailure { ex -> statusMessage.value = ex.message }
        }
    }

    fun createShareableReportUri(context: Context, result: PatchExecutionResult): Uri? {
        return runCatching {
            val jsonText = processingRepository.exportResultReportJson(result)
            val file = safeFileHandler.writeReportFile(
                "apk_modifier_report_${result.runId.take(8)}.json",
                jsonText
            )
            FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", file)
        }.getOrNull()
    }

    fun createShareableApkUri(context: Context, result: PatchExecutionResult.Success): Uri? {
        return runCatching {
            val file = File(result.outputApkPath)
            require(file.exists()) { "Output APK file not found." }
            FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", file)
        }.getOrNull()
    }

    fun notifyMessage(msg: String) {
        statusMessage.value = msg
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }
}

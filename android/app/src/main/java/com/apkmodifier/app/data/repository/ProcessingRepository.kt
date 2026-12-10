package com.apkmodifier.app.data.repository

import com.apkmodifier.app.core.security.SafeFileHandler
import com.apkmodifier.app.data.local.db.ProcessingHistoryDao
import com.apkmodifier.app.data.local.db.ProcessingHistoryEntity
import com.apkmodifier.app.data.remote.NetworkClientFactory
import com.apkmodifier.app.engine.interfaces.PatchEngine
import com.apkmodifier.app.engine.model.ApkAnalysisResult
import com.apkmodifier.app.engine.model.ModificationMetadata
import com.apkmodifier.app.engine.model.ModificationRecipe
import com.apkmodifier.app.engine.model.PatchExecutionResult
import com.apkmodifier.app.engine.model.ProcessingEvent
import com.apkmodifier.app.engine.model.ProcessingStage
import com.apkmodifier.app.engine.model.StageState
import com.apkmodifier.app.engine.model.StageStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class ActiveProcessingState(
    val isRunning: Boolean = false,
    val apkFileName: String = "",
    val apkPackageName: String? = null,
    val modificationId: String = "",
    val modificationTitle: String = "",
    val isSimulatedProvider: Boolean = true,
    val stages: List<StageState> = ProcessingStage.pipelineOrder.map { StageState(it) },
    val overallProgress: Float = 0f,
    val logs: List<String> = emptyList(),
    val finalResult: PatchExecutionResult? = null
)

class ProcessingRepository(
    private val historyDao: ProcessingHistoryDao,
    private val patchEngine: PatchEngine,
    private val safeFileHandler: SafeFileHandler
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = NetworkClientFactory.json
    private var activeJob: Job? = null
    private val configuredParams = ConcurrentHashMap<String, Map<String, String>>()
    private val configuredAssets = ConcurrentHashMap<String, Map<String, File>>()

    fun prepareRunConfiguration(
        modificationId: String,
        userParameters: Map<String, String>,
        userAssetFiles: Map<String, File>
    ) {
        configuredParams[modificationId] = userParameters.toMap()
        configuredAssets[modificationId] = userAssetFiles.toMap()
    }

    fun getRunConfiguration(modificationId: String): Pair<Map<String, String>, Map<String, File>> {
        return Pair(
            configuredParams[modificationId].orEmpty(),
            configuredAssets[modificationId].orEmpty()
        )
    }

    private val _activeState = MutableStateFlow(ActiveProcessingState())
    val activeState: StateFlow<ActiveProcessingState> = _activeState.asStateFlow()

    val history: Flow<List<PatchExecutionResult>> = historyDao.observeHistory().map { rows ->
        rows.mapNotNull { row ->
            runCatching { json.decodeFromString<PatchExecutionResult>(row.resultJson) }.getOrNull()
        }
    }

    fun startProcessing(
        apk: ApkAnalysisResult,
        modification: ModificationMetadata,
        recipe: ModificationRecipe,
        userParameters: Map<String, String> = emptyMap(),
        userAssetFiles: Map<String, File> = emptyMap()
    ) {
        activeJob?.cancel()
        val runKey = UUID.randomUUID().toString()
        val isolatedDir = safeFileHandler.createIsolatedRunDir(runKey)

        _activeState.value = ActiveProcessingState(
            isRunning = true,
            apkFileName = apk.fileName,
            apkPackageName = apk.packageName,
            modificationId = modification.id,
            modificationTitle = modification.title,
            isSimulatedProvider = !patchEngine.capabilities.isRealPatchingSupported,
            stages = ProcessingStage.pipelineOrder.map { StageState(it, StageStatus.PENDING) },
            overallProgress = 0f,
            logs = listOf("[INIT] Provider: ${patchEngine.capabilities.providerName}"),
            finalResult = null
        )

        activeJob = scope.launch {
            try {
                patchEngine.execute(
                    apkAnalysis = apk,
                    recipe = recipe,
                    modificationTitle = modification.title,
                    workingDirectory = isolatedDir,
                    userParameters = userParameters,
                    userAssetFiles = userAssetFiles
                ).collect { event ->
                    when (event) {
                        is ProcessingEvent.StageUpdated -> {
                            _activeState.update { curr ->
                                val updatedStages = curr.stages.map { st ->
                                    if (st.stage == event.stage) {
                                        st.copy(status = event.status, detail = event.logLine)
                                    } else {
                                        st
                                    }
                                }
                                curr.copy(
                                    stages = updatedStages,
                                    overallProgress = event.overallProgress,
                                    logs = curr.logs + event.logLine
                                )
                            }
                        }
                        is ProcessingEvent.Completed -> {
                            val result = event.result
                            persistResult(result)
                            _activeState.update { curr ->
                                val normalizedStages = when (result) {
                                    is PatchExecutionResult.Cancelled -> curr.stages.map { st ->
                                        if (st.status == StageStatus.RUNNING || st.status == StageStatus.PENDING) {
                                            st.copy(status = StageStatus.SKIPPED)
                                        } else st
                                    }
                                    is PatchExecutionResult.Failed -> curr.stages.map { st ->
                                        if (st.status == StageStatus.PENDING) {
                                            st.copy(status = StageStatus.SKIPPED)
                                        } else st
                                    }
                                    else -> curr.stages
                                }
                                curr.copy(
                                    isRunning = false,
                                    stages = normalizedStages,
                                    overallProgress = if (result is PatchExecutionResult.MockSimulated || result is PatchExecutionResult.Success) 1.0f else curr.overallProgress,
                                    finalResult = result
                                )
                            }
                        }
                    }
                }
            } finally {
                runCatching { isolatedDir.deleteRecursively() }
            }
        }
    }

    fun cancelActiveRun() {
        activeJob?.cancel()
    }

    suspend fun getResultByRunId(runId: String): PatchExecutionResult? = withContext(Dispatchers.IO) {
        val row = historyDao.getByRunId(runId) ?: return@withContext null
        runCatching { json.decodeFromString<PatchExecutionResult>(row.resultJson) }.getOrNull()
    }

    suspend fun getLatestResult(): PatchExecutionResult? = withContext(Dispatchers.IO) {
        val row = historyDao.getLatest() ?: return@withContext null
        runCatching { json.decodeFromString<PatchExecutionResult>(row.resultJson) }.getOrNull()
    }

    fun exportResultReportJson(result: PatchExecutionResult): String {
        return json.encodeToString(PatchExecutionResult.serializer(), result)
    }

    private suspend fun persistResult(result: PatchExecutionResult) {
        val statusType = when (result) {
            is PatchExecutionResult.MockSimulated -> "MOCK_SIMULATED"
            is PatchExecutionResult.Success -> "SUCCESS"
            is PatchExecutionResult.Failed -> "FAILED"
            is PatchExecutionResult.Cancelled -> "CANCELLED"
        }
        val entity = ProcessingHistoryEntity(
            runId = result.runId,
            apkAnalysisId = result.apkAnalysisId,
            sourceFileName = result.sourceFileName,
            sourcePackageName = result.sourcePackageName,
            modificationId = result.modificationId,
            modificationTitle = result.modificationTitle,
            statusType = statusType,
            isSimulated = result.isSimulated,
            resultJson = json.encodeToString(PatchExecutionResult.serializer(), result),
            finishedAtEpochMs = result.finishedAtEpochMs
        )
        historyDao.upsert(entity)
    }
}

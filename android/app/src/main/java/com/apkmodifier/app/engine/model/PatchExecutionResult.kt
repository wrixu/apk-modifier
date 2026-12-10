package com.apkmodifier.app.engine.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
sealed interface PatchExecutionResult {
    val runId: String
    val apkAnalysisId: String
    val sourceFileName: String
    val sourcePackageName: String?
    val modificationId: String
    val modificationTitle: String
    val isSimulated: Boolean
    val startedAtEpochMs: Long
    val finishedAtEpochMs: Long
    val logs: List<String>

    @Serializable
    @SerialName("mock_simulated")
    data class MockSimulated(
        override val runId: String,
        override val apkAnalysisId: String,
        override val sourceFileName: String,
        override val sourcePackageName: String?,
        override val modificationId: String,
        override val modificationTitle: String,
        override val startedAtEpochMs: Long,
        override val finishedAtEpochMs: Long,
        override val logs: List<String>,
        val validatedOperationsCount: Int,
        val compatibilitySummary: String,
        val providerName: String = "MockPatchEngine (Phase 1 Preview)",
        val disclaimer: String
    ) : PatchExecutionResult {
        override val isSimulated: Boolean = true
    }

    @Serializable
    @SerialName("success")
    data class Success(
        override val runId: String,
        override val apkAnalysisId: String,
        override val sourceFileName: String,
        override val sourcePackageName: String?,
        override val modificationId: String,
        override val modificationTitle: String,
        override val startedAtEpochMs: Long,
        override val finishedAtEpochMs: Long,
        override val logs: List<String>,
        val outputApkPath: String,
        val outputFileName: String,
        val outputFileSizeBytes: Long,
        val outputSha256: String,
        val signingScheme: String
    ) : PatchExecutionResult {
        override val isSimulated: Boolean = false
    }

    @Serializable
    @SerialName("failed")
    data class Failed(
        override val runId: String,
        override val apkAnalysisId: String,
        override val sourceFileName: String,
        override val sourcePackageName: String?,
        override val modificationId: String,
        override val modificationTitle: String,
        override val isSimulated: Boolean,
        override val startedAtEpochMs: Long,
        override val finishedAtEpochMs: Long,
        override val logs: List<String>,
        val failedStage: ProcessingStage,
        val errorCode: String,
        val errorMessage: String
    ) : PatchExecutionResult

    @Serializable
    @SerialName("cancelled")
    data class Cancelled(
        override val runId: String,
        override val apkAnalysisId: String,
        override val sourceFileName: String,
        override val sourcePackageName: String?,
        override val modificationId: String,
        override val modificationTitle: String,
        override val isSimulated: Boolean,
        override val startedAtEpochMs: Long,
        override val finishedAtEpochMs: Long,
        override val logs: List<String>,
        val cancelledAtStage: ProcessingStage
    ) : PatchExecutionResult
}

package com.apkmodifier.app.engine.model

import kotlinx.serialization.Serializable

@Serializable
enum class ProcessingStage(val orderIndex: Int) {
    PREPARING_APK(0),
    CHECKING_COMPATIBILITY(1),
    PREPARING_MODIFICATION(2),
    APPLYING_CHANGES(3),
    REBUILDING_APK(4),
    SIGNING_APK(5),
    VERIFYING_OUTPUT(6);

    companion object {
        val pipelineOrder: List<ProcessingStage> = entries.sortedBy { it.orderIndex }
    }
}

@Serializable
enum class StageStatus {
    PENDING,
    RUNNING,
    COMPLETED,
    FAILED,
    SKIPPED
}

data class StageState(
    val stage: ProcessingStage,
    val status: StageStatus = StageStatus.PENDING,
    val detail: String? = null
)

sealed interface ProcessingEvent {
    data class StageUpdated(
        val stage: ProcessingStage,
        val status: StageStatus,
        val overallProgress: Float,
        val logLine: String
    ) : ProcessingEvent

    data class Completed(
        val result: PatchExecutionResult
    ) : ProcessingEvent
}

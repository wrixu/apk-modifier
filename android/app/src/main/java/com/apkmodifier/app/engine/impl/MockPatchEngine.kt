package com.apkmodifier.app.engine.impl

import com.apkmodifier.app.engine.interfaces.CompatibilityChecker
import com.apkmodifier.app.engine.interfaces.EngineCapabilities
import com.apkmodifier.app.engine.interfaces.PatchEngine
import com.apkmodifier.app.engine.model.ApkAnalysisResult
import com.apkmodifier.app.engine.model.CompatibilityStatus
import com.apkmodifier.app.engine.model.ModificationRecipe
import com.apkmodifier.app.engine.model.PatchExecutionResult
import com.apkmodifier.app.engine.model.ProcessingEvent
import com.apkmodifier.app.engine.model.ProcessingStage
import com.apkmodifier.app.engine.model.StageStatus
import com.apkmodifier.app.engine.validation.RecipeSchemaValidator
import com.apkmodifier.app.engine.validation.RecipeValidationResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.io.File
import java.util.UUID

/**
 * Phase 1 clearly identified Mock Patching Provider.
 * Performs real local file checks, compatibility checks, and strict recipe schema validation,
 * then simulates the binary modification, rebuild, signing, and verification stages without
 * mutating the user's APK or falsely reporting a patched output file.
 */
class MockPatchEngine(
    private val compatibilityChecker: CompatibilityChecker = DefaultCompatibilityChecker(),
    private val stepDelayMs: Long = 520L
) : PatchEngine {

    override val capabilities: EngineCapabilities = EngineCapabilities(
        providerName = "MockPatchEngine (Phase 1 Preview)",
        isRealPatchingSupported = false,
        supportedSchemaVersion = 1
    )

    override fun execute(
        apkAnalysis: ApkAnalysisResult,
        recipe: ModificationRecipe,
        modificationTitle: String,
        workingDirectory: File,
        userParameters: Map<String, String>,
        userAssetFiles: Map<String, File>
    ): Flow<ProcessingEvent> = flow {
        val runId = UUID.randomUUID().toString()
        val startedAt = System.currentTimeMillis()
        val logs = mutableListOf<String>()
        var currentStage = ProcessingStage.PREPARING_APK

        fun appendLog(msg: String): String {
            logs += msg
            return msg
        }

        try {
            // Stage 1: Preparing APK
            currentStage = ProcessingStage.PREPARING_APK
            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.RUNNING,
                    overallProgress = 0.05f,
                    logLine = appendLog("[PREP] Verifying isolated workspace and APK artifact (${apkAnalysis.fileName})...")
                )
            )
            delay(stepDelayMs)

            val localFile = apkAnalysis.localFilePath?.let(::File)
            if (localFile == null || !localFile.exists() || !localFile.isFile) {
                val errMsg = "Source APK file is missing from isolated workspace. Please re-select the APK."
                emit(
                    ProcessingEvent.StageUpdated(
                        stage = currentStage,
                        status = StageStatus.FAILED,
                        overallProgress = 0.14f,
                        logLine = appendLog("[ERROR] $errMsg")
                    )
                )
                emit(
                    ProcessingEvent.Completed(
                        PatchExecutionResult.Failed(
                            runId = runId,
                            apkAnalysisId = apkAnalysis.id,
                            sourceFileName = apkAnalysis.fileName,
                            sourcePackageName = apkAnalysis.packageName,
                            modificationId = recipe.modificationId,
                            modificationTitle = modificationTitle,
                            isSimulated = true,
                            startedAtEpochMs = startedAt,
                            finishedAtEpochMs = System.currentTimeMillis(),
                            logs = logs.toList(),
                            failedStage = currentStage,
                            errorCode = "SOURCE_APK_MISSING",
                            errorMessage = errMsg
                        )
                    )
                )
                return@flow
            }

            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.COMPLETED,
                    overallProgress = 0.14f,
                    logLine = appendLog("[PREP] Isolated source verified (${localFile.length()} bytes, SHA-256=${apkAnalysis.fileSha256?.take(12) ?: "n/a"}...).")
                )
            )

            // Stage 2: Checking compatibility
            currentStage = ProcessingStage.CHECKING_COMPATIBILITY
            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.RUNNING,
                    overallProgress = 0.20f,
                    logLine = appendLog("[COMPAT] Evaluating APK metadata against recipe rules...")
                )
            )
            delay(stepDelayMs)

            val compatReport = compatibilityChecker.evaluate(apkAnalysis, recipe.compatibility)
            if (compatReport.status == CompatibilityStatus.INCOMPATIBLE) {
                emit(
                    ProcessingEvent.StageUpdated(
                        stage = currentStage,
                        status = StageStatus.FAILED,
                        overallProgress = 0.28f,
                        logLine = appendLog("[ERROR] Compatibility failed: ${compatReport.summaryReason}")
                    )
                )
                emit(
                    ProcessingEvent.Completed(
                        PatchExecutionResult.Failed(
                            runId = runId,
                            apkAnalysisId = apkAnalysis.id,
                            sourceFileName = apkAnalysis.fileName,
                            sourcePackageName = apkAnalysis.packageName,
                            modificationId = recipe.modificationId,
                            modificationTitle = modificationTitle,
                            isSimulated = true,
                            startedAtEpochMs = startedAt,
                            finishedAtEpochMs = System.currentTimeMillis(),
                            logs = logs.toList(),
                            failedStage = currentStage,
                            errorCode = "COMPATIBILITY_FAILED",
                            errorMessage = compatReport.summaryReason
                        )
                    )
                )
                return@flow
            }

            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.COMPLETED,
                    overallProgress = 0.28f,
                    logLine = appendLog("[COMPAT] ${compatReport.status.name}: ${compatReport.summaryReason}")
                )
            )

            // Stage 3: Preparing modification (Real strict schema check)
            currentStage = ProcessingStage.PREPARING_MODIFICATION
            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.RUNNING,
                    overallProgress = 0.35f,
                    logLine = appendLog("[RECIPE] Validating declarative schema v${recipe.schemaVersion} (${recipe.operations.size} ops)...")
                )
            )
            delay(stepDelayMs)

            when (val validation = RecipeSchemaValidator.validate(recipe)) {
                is RecipeValidationResult.Invalid -> {
                    val reason = validation.reasons.joinToString("; ")
                    emit(
                        ProcessingEvent.StageUpdated(
                            stage = currentStage,
                            status = StageStatus.FAILED,
                            overallProgress = 0.42f,
                            logLine = appendLog("[SECURITY] Recipe validation rejected: $reason")
                        )
                    )
                    emit(
                        ProcessingEvent.Completed(
                            PatchExecutionResult.Failed(
                                runId = runId,
                                apkAnalysisId = apkAnalysis.id,
                                sourceFileName = apkAnalysis.fileName,
                                sourcePackageName = apkAnalysis.packageName,
                                modificationId = recipe.modificationId,
                                modificationTitle = modificationTitle,
                                isSimulated = true,
                                startedAtEpochMs = startedAt,
                                finishedAtEpochMs = System.currentTimeMillis(),
                                logs = logs.toList(),
                                failedStage = currentStage,
                                errorCode = "RECIPE_VALIDATION_FAILED",
                                errorMessage = reason
                            )
                        )
                    )
                    return@flow
                }
                RecipeValidationResult.Valid -> {
                    emit(
                        ProcessingEvent.StageUpdated(
                            stage = currentStage,
                            status = StageStatus.COMPLETED,
                            overallProgress = 0.42f,
                            logLine = appendLog("[RECIPE] Security & schema validation passed (SHA-256=${recipe.sha256.take(12)}...).")
                        )
                    )
                }
            }

            // Stage 4: Applying changes (SIMULATED)
            currentStage = ProcessingStage.APPLYING_CHANGES
            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.RUNNING,
                    overallProgress = 0.50f,
                    logLine = appendLog("[SIMULATION] Dry-run planning ${recipe.operations.size} declarative operation(s); source APK stays untouched...")
                )
            )
            delay(stepDelayMs)
            recipe.operations.forEachIndexed { idx, op ->
                appendLog("  • [SIM-OP ${idx + 1}/${recipe.operations.size}] ${op::class.simpleName} -> ${op.targetPath}")
            }
            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.COMPLETED,
                    overallProgress = 0.58f,
                    logLine = appendLog("[SIMULATION] Operation plan verified (binary rewriting deferred to Phase 2).")
                )
            )

            // Stage 5: Rebuilding APK (SIMULATED)
            currentStage = ProcessingStage.REBUILDING_APK
            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.RUNNING,
                    overallProgress = 0.68f,
                    logLine = appendLog("[SIMULATION] Simulating AAPT2/DEX rebuild pipeline stage (no output APK generated)...")
                )
            )
            delay(stepDelayMs)
            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.COMPLETED,
                    overallProgress = 0.74f,
                    logLine = appendLog("[SIMULATION] Rebuild checkpoint complete.")
                )
            )

            // Stage 6: Signing APK (SIMULATED)
            currentStage = ProcessingStage.SIGNING_APK
            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.RUNNING,
                    overallProgress = 0.82f,
                    logLine = appendLog("[SIMULATION] Simulating APK Signature Scheme v2/v3 stage...")
                )
            )
            delay(stepDelayMs)
            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.COMPLETED,
                    overallProgress = 0.88f,
                    logLine = appendLog("[SIMULATION] Signing checkpoint complete (no signature modified).")
                )
            )

            // Stage 7: Verifying output (SIMULATED)
            currentStage = ProcessingStage.VERIFYING_OUTPUT
            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.RUNNING,
                    overallProgress = 0.94f,
                    logLine = appendLog("[SIMULATION] Finalizing Phase 1 preview execution report...")
                )
            )
            delay(stepDelayMs)
            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.COMPLETED,
                    overallProgress = 1.0f,
                    logLine = appendLog("[DONE] Preview simulation finished cleanly. Source APK was NOT modified.")
                )
            )

            emit(
                ProcessingEvent.Completed(
                    PatchExecutionResult.MockSimulated(
                        runId = runId,
                        apkAnalysisId = apkAnalysis.id,
                        sourceFileName = apkAnalysis.fileName,
                        sourcePackageName = apkAnalysis.packageName,
                        modificationId = recipe.modificationId,
                        modificationTitle = modificationTitle,
                        startedAtEpochMs = startedAt,
                        finishedAtEpochMs = System.currentTimeMillis(),
                        logs = logs.toList(),
                        validatedOperationsCount = recipe.operations.size,
                        compatibilitySummary = compatReport.summaryReason,
                        providerName = capabilities.providerName,
                        disclaimer = "Phase 1 Foundation Mock Execution: APK file was NOT patched or rebuilt."
                    )
                )
            )
        } catch (_: CancellationException) {
            appendLog("[CANCELLED] Workflow cancelled by user at stage ${currentStage.name}.")
            emit(
                ProcessingEvent.Completed(
                    PatchExecutionResult.Cancelled(
                        runId = runId,
                        apkAnalysisId = apkAnalysis.id,
                        sourceFileName = apkAnalysis.fileName,
                        sourcePackageName = apkAnalysis.packageName,
                        modificationId = recipe.modificationId,
                        modificationTitle = modificationTitle,
                        isSimulated = true,
                        startedAtEpochMs = startedAt,
                        finishedAtEpochMs = System.currentTimeMillis(),
                        logs = logs.toList(),
                        cancelledAtStage = currentStage
                    )
                )
            )
        } catch (ex: Exception) {
            val errMsg = ex.message ?: "Unexpected processing error."
            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.FAILED,
                    overallProgress = 1.0f,
                    logLine = appendLog("[ERROR] $errMsg")
                )
            )
            emit(
                ProcessingEvent.Completed(
                    PatchExecutionResult.Failed(
                        runId = runId,
                        apkAnalysisId = apkAnalysis.id,
                        sourceFileName = apkAnalysis.fileName,
                        sourcePackageName = apkAnalysis.packageName,
                        modificationId = recipe.modificationId,
                        modificationTitle = modificationTitle,
                        isSimulated = true,
                        startedAtEpochMs = startedAt,
                        finishedAtEpochMs = System.currentTimeMillis(),
                        logs = logs.toList(),
                        failedStage = currentStage,
                        errorCode = "UNEXPECTED_ENGINE_ERROR",
                        errorMessage = errMsg
                    )
                )
            )
        }
    }
}

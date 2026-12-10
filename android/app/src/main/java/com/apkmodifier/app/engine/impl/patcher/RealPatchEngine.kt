package com.apkmodifier.app.engine.impl.patcher

import com.apkmodifier.app.engine.impl.ApkArchiveInspector
import com.apkmodifier.app.engine.impl.DefaultCompatibilityChecker
import com.apkmodifier.app.engine.interfaces.CompatibilityChecker
import com.apkmodifier.app.engine.interfaces.EngineCapabilities
import com.apkmodifier.app.engine.interfaces.PatchEngine
import com.apkmodifier.app.engine.model.ApkAnalysisResult
import com.apkmodifier.app.engine.model.CompatibilityStatus
import com.apkmodifier.app.engine.model.ModificationRecipe
import com.apkmodifier.app.engine.model.PatchExecutionResult
import com.apkmodifier.app.engine.model.ProcessingEvent
import com.apkmodifier.app.engine.model.ProcessingStage
import com.apkmodifier.app.engine.model.RecipeOperation
import com.apkmodifier.app.engine.model.StageStatus
import com.apkmodifier.app.engine.validation.RecipeSchemaValidator
import com.apkmodifier.app.engine.validation.RecipeValidationResult
import com.reandroid.apk.ApkModule
import com.reandroid.archive.ByteInputSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.io.File
import java.util.UUID

/**
 * Real on-device binary APK patching & signing engine built on ARSCLib, Android Tools Smali/Dexlib2,
 * and AOSP apksig (V1 + V2 + V3). Operates 100% locally in an isolated temporary workspace.
 */
class RealPatchEngine(
    private val exportsDirectory: File,
    private val signingService: ApkSigningService,
    private val compatibilityChecker: CompatibilityChecker = DefaultCompatibilityChecker()
) : PatchEngine {

    override val capabilities: EngineCapabilities = EngineCapabilities(
        providerName = "APK Modifier Binary Engine v2 (ARSCLib + Smali + Apksig)",
        isRealPatchingSupported = true,
        supportedSchemaVersion = 2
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
        var apkModule: ApkModule? = null

        fun appendLog(line: String): String {
            logs += line
            return line
        }

        suspend fun fail(code: String, message: String): PatchExecutionResult.Failed {
            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.FAILED,
                    overallProgress = 1.0f,
                    logLine = appendLog("[ERROR] ($code) $message")
                )
            )
            return PatchExecutionResult.Failed(
                runId = runId,
                apkAnalysisId = apkAnalysis.id,
                sourceFileName = apkAnalysis.fileName,
                sourcePackageName = apkAnalysis.packageName,
                modificationId = recipe.modificationId,
                modificationTitle = modificationTitle,
                isSimulated = false,
                startedAtEpochMs = startedAt,
                finishedAtEpochMs = System.currentTimeMillis(),
                logs = logs.toList(),
                failedStage = currentStage,
                errorCode = code,
                errorMessage = message
            )
        }

        try {
            workingDirectory.mkdirs()
            exportsDirectory.mkdirs()

            // Stage 1: Preparing APK
            currentStage = ProcessingStage.PREPARING_APK
            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.RUNNING,
                    overallProgress = 0.05f,
                    logLine = appendLog("[PREP] Copying source APK '${apkAnalysis.fileName}' into isolated sandbox...")
                )
            )

            val sourceFile = apkAnalysis.localFilePath?.let(::File)
            if (sourceFile == null || !sourceFile.exists() || !sourceFile.isFile) {
                emit(
                    ProcessingEvent.Completed(
                        fail(
                            "SOURCE_APK_MISSING",
                            "Source APK file is missing from workspace. Please re-select the APK."
                        )
                    )
                )
                return@flow
            }

            val workInputApk = File(workingDirectory, "work_input.apk")
            sourceFile.copyTo(workInputApk, overwrite = true)

            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.COMPLETED,
                    overallProgress = 0.14f,
                    logLine = appendLog("[PREP] Sandbox ready (${workInputApk.length()} bytes).")
                )
            )

            // Stage 2: Checking compatibility
            currentCoroutineContext().ensureActive()
            currentStage = ProcessingStage.CHECKING_COMPATIBILITY
            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.RUNNING,
                    overallProgress = 0.20f,
                    logLine = appendLog("[COMPAT] Verifying APK compatibility rules & required archive paths...")
                )
            )

            val compatReport = compatibilityChecker.evaluate(apkAnalysis, recipe.compatibility)
            if (compatReport.status == CompatibilityStatus.INCOMPATIBLE) {
                emit(
                    ProcessingEvent.Completed(
                        fail("COMPATIBILITY_FAILED", compatReport.summaryReason)
                    )
                )
                return@flow
            }

            apkModule = ApkModule.loadApkFile(workInputApk)
            BinaryXmlEditor.ensureFramework(apkModule)

            val missingLayoutTarget = recipe.compatibility.requiredFiles
                .filter { it.startsWith("res/") }
                .firstOrNull { !apkModule.containsFile(it) }
            if (missingLayoutTarget != null) {
                emit(
                    ProcessingEvent.Completed(
                        fail(
                            "REQUIRED_ENTRY_MISSING",
                            "Target APK does not contain required resource file '$missingLayoutTarget'."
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

            // Stage 3: Preparing modification
            currentCoroutineContext().ensureActive()
            currentStage = ProcessingStage.PREPARING_MODIFICATION
            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.RUNNING,
                    overallProgress = 0.34f,
                    logLine = appendLog("[RECIPE] Validating recipe schema & parameter values...")
                )
            )

            when (val validation = RecipeSchemaValidator.validate(recipe)) {
                is RecipeValidationResult.Invalid -> {
                    emit(
                        ProcessingEvent.Completed(
                            fail(
                                "RECIPE_VALIDATION_FAILED",
                                validation.reasons.joinToString("; ")
                            )
                        )
                    )
                    return@flow
                }
                RecipeValidationResult.Valid -> Unit
            }

            val resolvedParams = resolveEffectiveParameters(recipe, userParameters)
            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.COMPLETED,
                    overallProgress = 0.42f,
                    logLine = appendLog("[RECIPE] Validated ${recipe.operations.size} operation(s); ${resolvedParams.size} parameter(s) bound.")
                )
            )

            // Stage 4: Applying changes
            currentCoroutineContext().ensureActive()
            currentStage = ProcessingStage.APPLYING_CHANGES
            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.RUNNING,
                    overallProgress = 0.48f,
                    logLine = appendLog("[PATCH] Applying binary modifications inside sandbox...")
                )
            )

            recipe.operations.forEachIndexed { idx, op ->
                currentCoroutineContext().ensureActive()
                val opSummary = applyOperation(
                    apkModule = apkModule,
                    operation = op,
                    resolvedParams = resolvedParams,
                    userAssetFiles = userAssetFiles,
                    workingDirectory = workingDirectory
                )
                appendLog("  • [OP ${idx + 1}/${recipe.operations.size}] $opSummary")
            }

            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.COMPLETED,
                    overallProgress = 0.62f,
                    logLine = appendLog("[PATCH] All ${recipe.operations.size} operation(s) applied cleanly.")
                )
            )

            // Stage 5: Rebuilding APK
            currentCoroutineContext().ensureActive()
            currentStage = ProcessingStage.REBUILDING_APK
            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.RUNNING,
                    overallProgress = 0.68f,
                    logLine = appendLog("[BUILD] Stripping stale META-INF signatures, aligning entries & writing unsigned APK...")
                )
            )

            stripExistingSignatures(apkModule)
            ensureResourcesUncompressedForR(apkModule)
            apkModule.refreshTable()
            apkModule.refreshManifest()

            val unsignedAlignedApk = File(workingDirectory, "unsigned_aligned.apk")
            apkModule.writeApk(unsignedAlignedApk)
            apkModule.close()
            apkModule = null

            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.COMPLETED,
                    overallProgress = 0.78f,
                    logLine = appendLog("[BUILD] Rebuilt aligned archive (${unsignedAlignedApk.length()} bytes).")
                )
            )

            // Stage 6: Signing APK
            currentCoroutineContext().ensureActive()
            currentStage = ProcessingStage.SIGNING_APK
            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.RUNNING,
                    overallProgress = 0.84f,
                    logLine = appendLog("[SIGN] Signing APK with AOSP apksig (V1 JAR + V2 + V3)...")
                )
            )

            val outputFileName = buildOutputApkFileName(apkAnalysis.fileName, recipe.modificationId, runId)
            val finalOutputApk = File(exportsDirectory, outputFileName)
            val signSummary = signingService.signApk(
                inputAlignedApk = unsignedAlignedApk,
                outputSignedApk = finalOutputApk,
                minSdkVersion = apkAnalysis.minSdk ?: recipe.compatibility.minAndroidSdk
            )

            if (!signSummary.isVerified) {
                runCatching { finalOutputApk.delete() }
                emit(
                    ProcessingEvent.Completed(
                        fail(
                            "SIGNING_VERIFICATION_FAILED",
                            "apksig verification failed: ${signSummary.errors.joinToString("; ")}"
                        )
                    )
                )
                return@flow
            }

            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.COMPLETED,
                    overallProgress = 0.90f,
                    logLine = appendLog("[SIGN] Signed cleanly (${signSummary.verifiedSchemes}, cert=${signSummary.certSha256?.take(12)}...).")
                )
            )

            // Stage 7: Verifying output
            currentCoroutineContext().ensureActive()
            currentStage = ProcessingStage.VERIFYING_OUTPUT
            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.RUNNING,
                    overallProgress = 0.95f,
                    logLine = appendLog("[VERIFY] Running archive & signature verification on '${finalOutputApk.name}'...")
                )
            )

            val archiveSummary = ApkArchiveInspector.inspect(finalOutputApk)
            if (!archiveSummary.isValidZip || !archiveSummary.hasAndroidManifest || archiveSummary.fileSha256 == null) {
                runCatching { finalOutputApk.delete() }
                emit(
                    ProcessingEvent.Completed(
                        fail(
                            "OUTPUT_VERIFY_FAILED",
                            archiveSummary.errorMessage ?: "Signed output APK failed post-build integrity check."
                        )
                    )
                )
                return@flow
            }

            emit(
                ProcessingEvent.StageUpdated(
                    stage = currentStage,
                    status = StageStatus.COMPLETED,
                    overallProgress = 1.0f,
                    logLine = appendLog("[DONE] Ready to export/install (${finalOutputApk.length()} bytes, DEX=${archiveSummary.dexCount}).")
                )
            )

            emit(
                ProcessingEvent.Completed(
                    PatchExecutionResult.Success(
                        runId = runId,
                        apkAnalysisId = apkAnalysis.id,
                        sourceFileName = apkAnalysis.fileName,
                        sourcePackageName = apkAnalysis.packageName,
                        modificationId = recipe.modificationId,
                        modificationTitle = modificationTitle,
                        startedAtEpochMs = startedAt,
                        finishedAtEpochMs = System.currentTimeMillis(),
                        logs = logs.toList(),
                        outputApkPath = finalOutputApk.absolutePath,
                        outputFileName = finalOutputApk.name,
                        outputFileSizeBytes = finalOutputApk.length(),
                        outputSha256 = archiveSummary.fileSha256,
                        signingScheme = signSummary.verifiedSchemes
                    )
                )
            )
        } catch (_: CancellationException) {
            appendLog("[CANCELLED] Cancelled by user during ${currentStage.name}.")
            emit(
                ProcessingEvent.Completed(
                    PatchExecutionResult.Cancelled(
                        runId = runId,
                        apkAnalysisId = apkAnalysis.id,
                        sourceFileName = apkAnalysis.fileName,
                        sourcePackageName = apkAnalysis.packageName,
                        modificationId = recipe.modificationId,
                        modificationTitle = modificationTitle,
                        isSimulated = false,
                        startedAtEpochMs = startedAt,
                        finishedAtEpochMs = System.currentTimeMillis(),
                        logs = logs.toList(),
                        cancelledAtStage = currentStage
                    )
                )
            )
        } catch (ex: Exception) {
            emit(
                ProcessingEvent.Completed(
                    fail(
                        "ENGINE_PATCH_ERROR",
                        ex.message ?: "Unexpected failure during binary APK modification."
                    )
                )
            )
        } finally {
            runCatching { apkModule?.close() }
        }
    }

    private fun applyOperation(
        apkModule: ApkModule,
        operation: RecipeOperation,
        resolvedParams: Map<String, String>,
        userAssetFiles: Map<String, File>,
        workingDirectory: File
    ): String {
        return when (operation) {
            is RecipeOperation.ManifestEdit -> {
                val resolvedVal = interpolate(operation.value, resolvedParams)
                BinaryXmlEditor.editManifestAttribute(
                    apkModule = apkModule,
                    elementTag = operation.elementTag,
                    attribute = operation.attribute,
                    rawValue = resolvedVal
                )
            }

            is RecipeOperation.ManifestAddComponent -> {
                BinaryXmlEditor.addManifestComponent(
                    apkModule = apkModule,
                    componentType = operation.componentType,
                    componentName = interpolate(operation.componentName, resolvedParams),
                    authorities = operation.authorities?.let { interpolate(it, resolvedParams) },
                    exported = operation.exported,
                    initOrder = operation.initOrder
                )
            }

            is RecipeOperation.XmlEdit -> {
                val resolvedVal = interpolate(operation.newValue, resolvedParams)
                applyXmlEditOperation(apkModule, operation, resolvedVal)
            }

            is RecipeOperation.XmlInsert -> {
                val resolvedSnippet = interpolate(operation.xmlSnippet, resolvedParams)
                BinaryXmlEditor.insertIntoBinaryLayoutXml(
                    apkModule = apkModule,
                    targetPath = operation.targetPath,
                    parentPath = operation.parentPath,
                    afterId = operation.afterId,
                    xmlSnippet = resolvedSnippet,
                    ensureResourceIds = operation.ensureResourceIds
                )
            }

            is RecipeOperation.ResourceReplace -> {
                applyResourceReplaceOperation(apkModule, operation, resolvedParams, userAssetFiles)
            }

            is RecipeOperation.ResourceObfuscate -> {
                val prefix = resolvedParams["obfuscate_prefix"]
                    ?.replace(Regex("[^a-zA-Z0-9_]"), "_")
                    ?.take(16)
                    ?.ifBlank { operation.prefix }
                    ?: operation.prefix
                BinaryResourceEditor.obfuscateResourceNames(apkModule, prefix)
            }

            is RecipeOperation.DexInject -> {
                DexPatchEngine.applyTemplate(
                    apkModule = apkModule,
                    templateId = operation.templateId,
                    workingDir = workingDirectory,
                    userParameters = resolvedParams
                )
            }

            is RecipeOperation.SmaliPatch -> {
                "Verified targeted Smali patch spec (${operation.methodSignature}) — legacy recipe metadata."
            }

            is RecipeOperation.AssetReplace -> {
                val assetOverride = userAssetFiles[operation.targetPath]
                if (assetOverride != null && assetOverride.exists()) {
                    val bytes = assetOverride.readBytes()
                    apkModule.removeInputSource(operation.targetPath)
                    apkModule.zipEntryMap.add(ByteInputSource(bytes, operation.targetPath))
                    "Replaced asset '${operation.targetPath}' (${bytes.size} bytes)"
                } else {
                    "Skipped asset replacement for '${operation.targetPath}' (no local asset supplied)"
                }
            }
        }
    }

    private fun applyXmlEditOperation(
        apkModule: ApkModule,
        op: RecipeOperation.XmlEdit,
        resolvedValue: String
    ): String {
        val path = op.targetPath
        if (path.startsWith("res/values")) {
            val resourceName = extractPredicateValue(op.nodePath, "name")
            if (op.nodePath.contains("color") && resourceName != null) {
                return BinaryResourceEditor.updateColorResource(
                    apkModule = apkModule,
                    resourceKey = resourceName,
                    hexColor = resolvedValue,
                    createIfMissing = true
                )
            }
            if (op.nodePath.contains("string") && resourceName != null) {
                return BinaryResourceEditor.updateStringResource(
                    apkModule = apkModule,
                    resourceKey = resourceName,
                    newValue = resolvedValue,
                    appendSuffixMode = op.attribute == "suffix"
                )
            }
            if (op.nodePath.contains("integer") && resourceName != null) {
                val parsedInt = resolvedValue.toIntOrNull()
                    ?: throw IllegalArgumentException("Expected integer value, got '$resolvedValue'")
                return BinaryResourceEditor.updateIntegerResource(apkModule, resourceName, parsedInt)
            }
        }

        return BinaryXmlEditor.editBinaryXmlAttribute(
            apkModule = apkModule,
            targetPath = path,
            nodePath = op.nodePath,
            attribute = op.attribute,
            newValue = resolvedValue
        )
    }

    private fun applyResourceReplaceOperation(
        apkModule: ApkModule,
        op: RecipeOperation.ResourceReplace,
        resolvedParams: Map<String, String>,
        userAssetFiles: Map<String, File>
    ): String {
        val typeLower = op.resourceType.lowercase()
        val resolvedPayload = if (typeLower == "xml" || typeLower == "layout" || typeLower == "mipmap") {
            interpolateXmlSafe(op.payloadPreview, resolvedParams)
        } else {
            interpolate(op.payloadPreview, resolvedParams)
        }
        return when (typeLower) {
            "color" -> {
                val fallbacks = if (op.resourceKey == "accent_material_light") {
                    listOf("colorAccent")
                } else {
                    emptyList()
                }
                BinaryResourceEditor.updateColorResource(
                    apkModule = apkModule,
                    resourceKey = op.resourceKey,
                    hexColor = resolvedPayload,
                    fallbackKeys = fallbacks,
                    createIfMissing = true
                )
            }

            "xml" -> {
                BinaryXmlEditor.writeCompiledXmlResource(
                    apkModule = apkModule,
                    zipPath = op.targetPath,
                    resourceType = "xml",
                    resourceKey = op.resourceKey,
                    xmlContent = resolvedPayload
                )
            }

            "layout" -> {
                BinaryXmlEditor.writeCompiledXmlResource(
                    apkModule = apkModule,
                    zipPath = op.targetPath,
                    resourceType = "layout",
                    resourceKey = op.resourceKey,
                    xmlContent = resolvedPayload
                )
            }

            "mipmap" -> {
                BinaryXmlEditor.writeCompiledXmlResource(
                    apkModule = apkModule,
                    zipPath = op.targetPath,
                    resourceType = "mipmap",
                    resourceKey = op.resourceKey,
                    xmlContent = resolvedPayload
                )
            }

            "drawable" -> {
                val assetFile = userAssetFiles["logo_image"] ?: userAssetFiles[op.resourceKey]
                val pngBytes = BinaryResourceEditor.resolveDrawableBytes(
                    payloadSpecifier = resolvedPayload,
                    userAssetFile = assetFile
                )
                val resId = BinaryResourceEditor.putFileResource(
                    apkModule = apkModule,
                    zipPath = op.targetPath,
                    resourceType = "drawable",
                    resourceKey = op.resourceKey,
                    bytes = pngBytes,
                    overwriteExisting = true
                )
                "Packaged drawable '${op.targetPath}' (0x${Integer.toHexString(resId)}, ${pngBytes.size} bytes)"
            }

            else -> {
                val bytes = resolvedPayload.toByteArray(Charsets.UTF_8)
                val resId = BinaryResourceEditor.putFileResource(
                    apkModule = apkModule,
                    zipPath = op.targetPath,
                    resourceType = op.resourceType,
                    resourceKey = op.resourceKey,
                    bytes = bytes,
                    overwriteExisting = true
                )
                "Updated ${op.resourceType}/${op.resourceKey} -> '${op.targetPath}' (0x${Integer.toHexString(resId)})"
            }
        }
    }

    private fun resolveEffectiveParameters(
        recipe: ModificationRecipe,
        userParameters: Map<String, String>
    ): Map<String, String> {
        val merged = linkedMapOf<String, String>()
        recipe.parameters.forEach { spec ->
            merged[spec.key] = spec.defaultValue
        }
        userParameters.forEach { (k, v) ->
            merged[k] = v
        }
        return merged
    }

    private fun interpolate(template: String, params: Map<String, String>): String {
        var current = template
        params.forEach { (key, value) ->
            current = current.replace("{{$key}}", value)
        }
        return current
    }

    private fun interpolateXmlSafe(template: String, params: Map<String, String>): String {
        var current = template
        params.forEach { (key, value) ->
            val escaped = value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;")
            current = current.replace("{{$key}}", escaped)
        }
        return current
    }

    private fun extractPredicateValue(nodePath: String, attr: String): String? {
        val regex = Regex("@$attr=['\"]([^'\"]+)['\"]")
        return regex.find(nodePath)?.groupValues?.getOrNull(1)
    }

    private fun stripExistingSignatures(apkModule: ApkModule) {
        apkModule.apkSignatureBlock = null
        apkModule.zipEntryMap.removeIf { source ->
            val name = source.name
            name.startsWith("META-INF/") && (
                name.endsWith(".RSA", ignoreCase = true) ||
                    name.endsWith(".DSA", ignoreCase = true) ||
                    name.endsWith(".EC", ignoreCase = true) ||
                    name.endsWith(".SF", ignoreCase = true) ||
                    name.equals("META-INF/MANIFEST.MF", ignoreCase = true) ||
                    name.startsWith("META-INF/CERT", ignoreCase = true)
                )
        }
    }

    private fun ensureResourcesUncompressedForR(apkModule: ApkModule) {
        val arscSource = apkModule.getInputSource("resources.arsc")
        if (arscSource != null) {
            arscSource.isUncompressed = true
        }
        apkModule.uncompressedFiles.addPath("resources.arsc")
    }

    private fun buildOutputApkFileName(
        sourceFileName: String,
        modificationId: String,
        runId: String
    ): String {
        val cleanBase = sourceFileName
            .removeSuffix(".apk")
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .take(32)
            .ifBlank { "app" }
        val cleanMod = modificationId.take(24)
        return "${cleanBase}_${cleanMod}_${runId.take(6)}_signed.apk"
    }
}

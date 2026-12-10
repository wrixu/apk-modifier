package com.apkmodifier.app

import com.apkmodifier.app.engine.impl.MockPatchEngine
import com.apkmodifier.app.engine.model.ApkAnalysisResult
import com.apkmodifier.app.engine.model.ApkAnalysisStatus
import com.apkmodifier.app.engine.model.ApkSignatureInfo
import com.apkmodifier.app.engine.model.CompatibilityRules
import com.apkmodifier.app.engine.model.ModificationRecipe
import com.apkmodifier.app.engine.model.PatchExecutionResult
import com.apkmodifier.app.engine.model.ProcessingEvent
import com.apkmodifier.app.engine.model.ProcessingStage
import com.apkmodifier.app.engine.model.RecipeOperation
import com.apkmodifier.app.engine.model.StageStatus
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MockPatchEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createDummyApkAnalysis(path: String, pkg: String = "com.example.demo") = ApkAnalysisResult(
        id = "apk-test",
        fileName = "demo.apk",
        localFilePath = path,
        sourceUri = null,
        fileSizeBytes = 1024L,
        fileSha256 = "d".repeat(64),
        packageName = pkg,
        appLabel = "Demo",
        versionName = "1.0",
        versionCode = 1L,
        minSdk = 26,
        targetSdk = 35,
        signatureInfo = ApkSignatureInfo(true, "v2"),
        hasAndroidManifest = true,
        hasResourcesArsc = true,
        dexCount = 1,
        archiveEntryCount = 5,
        nativeAbis = emptyList(),
        permissions = emptyList(),
        status = ApkAnalysisStatus.ANALYZED,
        analyzedAtEpochMs = 1_000L
    )

    private fun createRecipe(targetPackages: List<String> = listOf("*")) = ModificationRecipe(
        schemaVersion = 1,
        modificationId = "demo-mod",
        recipeVersion = "1.0.0",
        engineMinVersion = 1,
        sha256 = "e".repeat(64),
        compatibility = CompatibilityRules(targetPackages = targetPackages),
        operations = listOf(
            RecipeOperation.ManifestEdit(
                elementTag = "application",
                attribute = "android:supportsRtl",
                value = "true",
                description = "Enable RTL"
            )
        )
    )

    @Test
    fun `executes all 7 stages and returns explicit MockSimulated result`() = runTest {
        val apkFile = tempFolder.newFile("demo.apk").apply { writeBytes(byteArrayOf(0x50, 0x4B)) }
        val workDir = tempFolder.newFolder("work")
        val engine = MockPatchEngine(stepDelayMs = 0L)

        val events = engine.execute(
            apkAnalysis = createDummyApkAnalysis(apkFile.absolutePath),
            recipe = createRecipe(),
            modificationTitle = "RTL Support",
            workingDirectory = workDir
        ).toList()

        val completedStages = events
            .filterIsInstance<ProcessingEvent.StageUpdated>()
            .filter { it.status == StageStatus.COMPLETED }
            .map { it.stage }

        assertEquals(ProcessingStage.pipelineOrder, completedStages)

        val completedEvent = events.filterIsInstance<ProcessingEvent.Completed>().single()
        assertTrue(completedEvent.result is PatchExecutionResult.MockSimulated)
        assertTrue(completedEvent.result.isSimulated)
    }

    @Test
    fun `fails at compatibility stage when package does not match`() = runTest {
        val apkFile = tempFolder.newFile("demo.apk").apply { writeBytes(byteArrayOf(0x50, 0x4B)) }
        val workDir = tempFolder.newFolder("work2")
        val engine = MockPatchEngine(stepDelayMs = 0L)

        val events = engine.execute(
            apkAnalysis = createDummyApkAnalysis(apkFile.absolutePath, pkg = "com.unrelated.app"),
            recipe = createRecipe(targetPackages = listOf("org.fossify.musicplayer")),
            modificationTitle = "Targeted Mod",
            workingDirectory = workDir
        ).toList()

        val completedEvent = events.filterIsInstance<ProcessingEvent.Completed>().single()
        val failed = completedEvent.result as PatchExecutionResult.Failed
        assertEquals(ProcessingStage.CHECKING_COMPATIBILITY, failed.failedStage)
        assertEquals("COMPATIBILITY_FAILED", failed.errorCode)
    }
}

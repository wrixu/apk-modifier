package com.apkmodifier.app

import com.apkmodifier.app.data.remote.NetworkClientFactory
import com.apkmodifier.app.engine.model.CompatibilityRules
import com.apkmodifier.app.engine.model.ModificationCategory
import com.apkmodifier.app.engine.model.ModificationMetadata
import com.apkmodifier.app.engine.model.PatchExecutionResult
import com.apkmodifier.app.engine.model.ProcessingStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SerializationRoundTripTest {

    private val json = NetworkClientFactory.json

    @Test
    fun `round-trips ModificationMetadata and all PatchExecutionResult subtypes`() {
        val meta = ModificationMetadata(
            id = "rtl-arabic-layout-enabler",
            slug = "rtl-arabic-layout-enabler",
            title = "RTL Support",
            summary = "Enables RTL",
            description = "Full description",
            category = ModificationCategory.LOCALIZATION,
            version = "1.2.0",
            author = "Core",
            isFeatured = true,
            tags = listOf("rtl"),
            compatibility = CompatibilityRules(),
            dependencies = listOf("AndroidManifest.xml"),
            expectedChanges = listOf("Enable supportsRtl"),
            warnings = emptyList(),
            limitations = emptyList(),
            recipeSha256 = "f".repeat(64),
            updatedAt = "2026-12-08T10:00:00Z"
        )
        val encodedMeta = json.encodeToString(ModificationMetadata.serializer(), meta)
        val decodedMeta = json.decodeFromString(ModificationMetadata.serializer(), encodedMeta)
        assertEquals(meta, decodedMeta)

        val results: List<PatchExecutionResult> = listOf(
            PatchExecutionResult.MockSimulated(
                runId = "r1",
                apkAnalysisId = "a1",
                sourceFileName = "app.apk",
                sourcePackageName = "com.demo",
                modificationId = "rtl-arabic-layout-enabler",
                modificationTitle = "RTL Support",
                startedAtEpochMs = 100L,
                finishedAtEpochMs = 200L,
                logs = listOf("line1"),
                validatedOperationsCount = 2,
                compatibilitySummary = "OK",
                disclaimer = "Simulated only"
            ),
            PatchExecutionResult.Failed(
                runId = "r2",
                apkAnalysisId = "a1",
                sourceFileName = "app.apk",
                sourcePackageName = "com.demo",
                modificationId = "rtl-arabic-layout-enabler",
                modificationTitle = "RTL Support",
                isSimulated = true,
                startedAtEpochMs = 100L,
                finishedAtEpochMs = 150L,
                logs = listOf("err"),
                failedStage = ProcessingStage.CHECKING_COMPATIBILITY,
                errorCode = "COMPAT",
                errorMessage = "Mismatch"
            ),
            PatchExecutionResult.Cancelled(
                runId = "r3",
                apkAnalysisId = "a1",
                sourceFileName = "app.apk",
                sourcePackageName = "com.demo",
                modificationId = "rtl-arabic-layout-enabler",
                modificationTitle = "RTL Support",
                isSimulated = true,
                startedAtEpochMs = 100L,
                finishedAtEpochMs = 120L,
                logs = emptyList(),
                cancelledAtStage = ProcessingStage.PREPARING_MODIFICATION
            )
        )

        results.forEach { result ->
            val raw = json.encodeToString(PatchExecutionResult.serializer(), result)
            val back = json.decodeFromString(PatchExecutionResult.serializer(), raw)
            assertEquals(result, back)
            assertTrue(back.isSimulated)
        }
    }
}

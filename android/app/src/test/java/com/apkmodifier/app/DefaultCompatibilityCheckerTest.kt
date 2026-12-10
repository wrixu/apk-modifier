package com.apkmodifier.app

import com.apkmodifier.app.engine.impl.DefaultCompatibilityChecker
import com.apkmodifier.app.engine.model.ApkAnalysisResult
import com.apkmodifier.app.engine.model.ApkAnalysisStatus
import com.apkmodifier.app.engine.model.ApkSignatureInfo
import com.apkmodifier.app.engine.model.CompatibilityRules
import com.apkmodifier.app.engine.model.CompatibilityStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class DefaultCompatibilityCheckerTest {

    private val checker = DefaultCompatibilityChecker()

    private fun sampleApk(
        packageName: String? = "org.fossify.musicplayer",
        versionCode: Long? = 120L,
        hasResources: Boolean = true,
        dexCount: Int = 1,
        status: ApkAnalysisStatus = ApkAnalysisStatus.ANALYZED
    ) = ApkAnalysisResult(
        id = "apk-1",
        fileName = "music.apk",
        localFilePath = "/tmp/music.apk",
        sourceUri = null,
        fileSizeBytes = 4_000_000L,
        fileSha256 = "c".repeat(64),
        packageName = packageName,
        appLabel = "Music",
        versionName = "1.2.0",
        versionCode = versionCode,
        minSdk = 26,
        targetSdk = 35,
        signatureInfo = ApkSignatureInfo(true, "v2/v3"),
        hasAndroidManifest = true,
        hasResourcesArsc = hasResources,
        dexCount = dexCount,
        archiveEntryCount = 42,
        nativeAbis = emptyList(),
        permissions = emptyList(),
        status = status,
        analyzedAtEpochMs = 1_000L
    )

    @Test
    fun `returns unknown when apk is null`() {
        val report = checker.evaluate(null, CompatibilityRules())
        assertEquals(CompatibilityStatus.UNKNOWN, report.status)
    }

    @Test
    fun `evaluates wildcard and specific package rules accurately`() {
        val genericRules = CompatibilityRules(
            targetPackages = listOf("*"),
            requiresResourcesArsc = true
        )
        assertEquals(CompatibilityStatus.COMPATIBLE, checker.evaluate(sampleApk(), genericRules).status)

        val targetedRules = CompatibilityRules(
            targetPackages = listOf("org.fossify.musicplayer"),
            minVersionCode = 10,
            maxVersionCode = 500,
            requiresResourcesArsc = true,
            requiresDex = true
        )
        assertEquals(CompatibilityStatus.COMPATIBLE, checker.evaluate(sampleApk(), targetedRules).status)
        assertEquals(
            CompatibilityStatus.INCOMPATIBLE,
            checker.evaluate(sampleApk(packageName = "com.other.app"), targetedRules).status
        )
        assertEquals(
            CompatibilityStatus.INCOMPATIBLE,
            checker.evaluate(sampleApk(versionCode = 900L), targetedRules).status
        )
    }

    @Test
    fun `returns incompatible for invalid archives or missing resources`() {
        val rules = CompatibilityRules(requiresResourcesArsc = true)
        assertEquals(
            CompatibilityStatus.INCOMPATIBLE,
            checker.evaluate(sampleApk(hasResources = false), rules).status
        )
        assertEquals(
            CompatibilityStatus.INCOMPATIBLE,
            checker.evaluate(sampleApk(status = ApkAnalysisStatus.INVALID_ARCHIVE), rules).status
        )
    }
}

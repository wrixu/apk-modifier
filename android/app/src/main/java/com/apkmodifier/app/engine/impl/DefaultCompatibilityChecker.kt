package com.apkmodifier.app.engine.impl

import com.apkmodifier.app.engine.interfaces.CompatibilityChecker
import com.apkmodifier.app.engine.model.ApkAnalysisResult
import com.apkmodifier.app.engine.model.ApkAnalysisStatus
import com.apkmodifier.app.engine.model.CompatibilityCheckItem
import com.apkmodifier.app.engine.model.CompatibilityReport
import com.apkmodifier.app.engine.model.CompatibilityRules
import com.apkmodifier.app.engine.model.CompatibilityStatus

class DefaultCompatibilityChecker : CompatibilityChecker {

    override fun evaluate(
        apk: ApkAnalysisResult?,
        rules: CompatibilityRules
    ): CompatibilityReport {
        if (apk == null) {
            return CompatibilityReport(
                status = CompatibilityStatus.UNKNOWN,
                checks = emptyList(),
                summaryReason = "No APK selected for compatibility evaluation."
            )
        }

        if (apk.status == ApkAnalysisStatus.INVALID_ARCHIVE || apk.status == ApkAnalysisStatus.ERROR) {
            return CompatibilityReport(
                status = CompatibilityStatus.INCOMPATIBLE,
                checks = listOf(
                    CompatibilityCheckItem(
                        ruleName = "Archive Integrity",
                        passed = false,
                        detail = apk.errorMessage ?: "Archive is invalid or unreadable.",
                        isBlocking = true
                    )
                ),
                summaryReason = "Selected file is not a valid APK archive."
            )
        }

        val checks = mutableListOf<CompatibilityCheckItem>()

        // 1. Target package match
        val wildcardAllowed = rules.targetPackages.isEmpty() || rules.targetPackages.contains("*")
        if (!wildcardAllowed) {
            val pkg = apk.packageName
            val matches = pkg != null && rules.targetPackages.any { it.equals(pkg, ignoreCase = false) }
            checks += CompatibilityCheckItem(
                ruleName = "Target Package",
                passed = matches,
                detail = if (matches) {
                    "Matches target package $pkg"
                } else {
                    "Requires ${rules.targetPackages.joinToString(", ")}; found ${pkg ?: "unknown"}"
                },
                isBlocking = true
            )
        } else {
            checks += CompatibilityCheckItem(
                ruleName = "Target Package",
                passed = true,
                detail = "Generic recipe supports any compatible Android package",
                isBlocking = false
            )
        }

        // 2. Version code bounds
        if (rules.minVersionCode != null || rules.maxVersionCode != null) {
            val vc = apk.versionCode
            val passed = vc != null &&
                (rules.minVersionCode == null || vc >= rules.minVersionCode) &&
                (rules.maxVersionCode == null || vc <= rules.maxVersionCode)
            checks += CompatibilityCheckItem(
                ruleName = "Version Code Range",
                passed = passed,
                detail = if (vc == null) {
                    "Version code unavailable from APK metadata"
                } else {
                    "APK versionCode=$vc (supported: ${rules.supportedVersionsLabel})"
                },
                isBlocking = vc != null
            )
        }

        // 3. Minimum SDK compatibility
        val apkMinSdk = apk.minSdk
        if (apkMinSdk != null) {
            val sdkOk = apkMinSdk >= 21
            checks += CompatibilityCheckItem(
                ruleName = "Android SDK Floor",
                passed = sdkOk,
                detail = "APK minSdk=$apkMinSdk, recipe target baseline API ${rules.minAndroidSdk}+",
                isBlocking = false
            )
        }

        // 4. Archive structure checks
        if (rules.requiresResourcesArsc) {
            checks += CompatibilityCheckItem(
                ruleName = "Compiled Resources (resources.arsc)",
                passed = apk.hasResourcesArsc,
                detail = if (apk.hasResourcesArsc) "resources.arsc present" else "Missing resources.arsc",
                isBlocking = true
            )
        }

        if (rules.requiresDex) {
            val hasDex = apk.dexCount > 0
            checks += CompatibilityCheckItem(
                ruleName = "DEX Bytecode",
                passed = hasDex,
                detail = if (hasDex) "Found ${apk.dexCount} classes.dex file(s)" else "No DEX bytecode found",
                isBlocking = true
            )
        }

        checks += CompatibilityCheckItem(
            ruleName = "AndroidManifest.xml",
            passed = apk.hasAndroidManifest,
            detail = if (apk.hasAndroidManifest) "AndroidManifest.xml present" else "Missing AndroidManifest.xml",
            isBlocking = true
        )

        val blockingFailed = checks.any { it.isBlocking && !it.passed }
        val nonBlockingFailed = checks.any { !it.isBlocking && !it.passed }

        val finalStatus = when {
            blockingFailed -> CompatibilityStatus.INCOMPATIBLE
            apk.status == ApkAnalysisStatus.PARTIAL || nonBlockingFailed -> CompatibilityStatus.PARTIALLY_COMPATIBLE
            else -> CompatibilityStatus.COMPATIBLE
        }

        val summary = when (finalStatus) {
            CompatibilityStatus.COMPATIBLE -> "All structural and version checks passed."
            CompatibilityStatus.PARTIALLY_COMPATIBLE -> "Archive is structurally compatible, though some metadata could not be verified."
            CompatibilityStatus.INCOMPATIBLE -> checks.firstOrNull { it.isBlocking && !it.passed }?.detail
                ?: "APK does not satisfy recipe requirements."
            CompatibilityStatus.UNKNOWN -> "Compatibility unknown."
        }

        return CompatibilityReport(
            status = finalStatus,
            checks = checks,
            summaryReason = summary
        )
    }
}

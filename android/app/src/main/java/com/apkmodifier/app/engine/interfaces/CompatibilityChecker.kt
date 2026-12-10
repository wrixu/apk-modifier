package com.apkmodifier.app.engine.interfaces

import com.apkmodifier.app.engine.model.ApkAnalysisResult
import com.apkmodifier.app.engine.model.CompatibilityReport
import com.apkmodifier.app.engine.model.CompatibilityRules

interface CompatibilityChecker {
    fun evaluate(
        apk: ApkAnalysisResult?,
        rules: CompatibilityRules
    ): CompatibilityReport
}

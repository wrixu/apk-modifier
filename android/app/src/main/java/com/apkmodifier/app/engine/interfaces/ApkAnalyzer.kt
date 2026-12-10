package com.apkmodifier.app.engine.interfaces

import com.apkmodifier.app.engine.model.ApkAnalysisResult
import java.io.File

interface ApkAnalyzer {
    suspend fun analyze(
        apkFile: File,
        sourceUri: String?,
        displayName: String?
    ): ApkAnalysisResult
}

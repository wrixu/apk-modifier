package com.apkmodifier.app.engine.interfaces

import com.apkmodifier.app.engine.model.ApkAnalysisResult
import com.apkmodifier.app.engine.model.ModificationRecipe
import com.apkmodifier.app.engine.model.ProcessingEvent
import kotlinx.coroutines.flow.Flow
import java.io.File

data class EngineCapabilities(
    val providerName: String,
    val isRealPatchingSupported: Boolean,
    val supportedSchemaVersion: Int
)

interface PatchEngine {
    val capabilities: EngineCapabilities

    fun execute(
        apkAnalysis: ApkAnalysisResult,
        recipe: ModificationRecipe,
        modificationTitle: String,
        workingDirectory: File,
        userParameters: Map<String, String> = emptyMap(),
        userAssetFiles: Map<String, File> = emptyMap()
    ): Flow<ProcessingEvent>
}

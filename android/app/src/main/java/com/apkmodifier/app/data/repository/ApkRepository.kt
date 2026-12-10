package com.apkmodifier.app.data.repository

import android.net.Uri
import com.apkmodifier.app.core.security.SafeFileHandler
import com.apkmodifier.app.data.local.db.RecentApkDao
import com.apkmodifier.app.data.local.db.RecentApkEntity
import com.apkmodifier.app.data.local.prefs.UserPreferencesRepository
import com.apkmodifier.app.data.remote.NetworkClientFactory
import com.apkmodifier.app.engine.interfaces.ApkAnalyzer
import com.apkmodifier.app.engine.model.ApkAnalysisResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.io.File

class ApkRepository(
    private val recentApkDao: RecentApkDao,
    private val prefsRepository: UserPreferencesRepository,
    private val safeFileHandler: SafeFileHandler,
    private val apkAnalyzer: ApkAnalyzer
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = NetworkClientFactory.json

    val recentApks: Flow<List<ApkAnalysisResult>> = recentApkDao.observeRecentApks().map { entities ->
        entities.mapNotNull { entity ->
            runCatching { json.decodeFromString<ApkAnalysisResult>(entity.analysisJson) }.getOrNull()
        }
    }

    val selectedApk: StateFlow<ApkAnalysisResult?> = combine(
        recentApks,
        prefsRepository.preferencesFlow
    ) { list, prefs ->
        val selectedId = prefs.selectedApkId
        if (selectedId != null) {
            list.firstOrNull { it.id == selectedId } ?: list.firstOrNull()
        } else {
            list.firstOrNull()
        }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    suspend fun importAndAnalyzeSafUri(uri: Uri): Result<ApkAnalysisResult> = withContext(Dispatchers.IO) {
        val imported = safeFileHandler.importApkFromUri(uri).getOrElse { ex ->
            return@withContext Result.failure(ex)
        }
        val analysis = apkAnalyzer.analyze(
            apkFile = imported.file,
            sourceUri = uri.toString(),
            displayName = imported.originalDisplayName
        )
        persistAnalysis(analysis)
        Result.success(analysis)
    }

    suspend fun reanalyzeApk(current: ApkAnalysisResult): Result<ApkAnalysisResult> = withContext(Dispatchers.IO) {
        val path = current.localFilePath ?: return@withContext Result.failure(
            IllegalStateException("Local APK copy is missing from isolated workspace.")
        )
        val file = File(path)
        if (!file.exists()) {
            return@withContext Result.failure(
                IllegalStateException("Cached APK file was cleared. Please re-select the APK.")
            )
        }
        val refreshed = apkAnalyzer.analyze(
            apkFile = file,
            sourceUri = current.sourceUri,
            displayName = current.fileName
        ).copy(id = current.id)
        persistAnalysis(refreshed)
        Result.success(refreshed)
    }

    suspend fun selectRecentApk(id: String) {
        prefsRepository.setSelectedApkId(id)
    }

    suspend fun deleteRecentApk(id: String) = withContext(Dispatchers.IO) {
        val existing = recentApkDao.getById(id)
        if (existing?.localFilePath != null) {
            runCatching { File(existing.localFilePath).delete() }
        }
        recentApkDao.deleteById(id)
        val next = recentApkDao.getLatest()
        prefsRepository.setSelectedApkId(next?.id)
    }

    private suspend fun persistAnalysis(analysis: ApkAnalysisResult) {
        val entity = RecentApkEntity(
            id = analysis.id,
            fileName = analysis.fileName,
            packageName = analysis.packageName,
            appLabel = analysis.appLabel,
            versionName = analysis.versionName,
            versionCode = analysis.versionCode,
            fileSizeBytes = analysis.fileSizeBytes,
            localFilePath = analysis.localFilePath,
            analysisStatus = analysis.status.name,
            analysisJson = json.encodeToString(ApkAnalysisResult.serializer(), analysis),
            analyzedAtEpochMs = analysis.analyzedAtEpochMs
        )
        recentApkDao.upsert(entity)
        prefsRepository.setSelectedApkId(analysis.id)
    }
}

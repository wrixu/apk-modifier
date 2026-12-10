package com.apkmodifier.app.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "recent_apks")
data class RecentApkEntity(
    @PrimaryKey val id: String,
    val fileName: String,
    val packageName: String?,
    val appLabel: String?,
    val versionName: String?,
    val versionCode: Long?,
    val fileSizeBytes: Long,
    val localFilePath: String?,
    val analysisStatus: String,
    val analysisJson: String,
    val analyzedAtEpochMs: Long
)

@Entity(tableName = "cached_modifications")
data class CachedModificationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val summary: String,
    val category: String,
    val isFeatured: Boolean,
    val version: String,
    val targetPackagesText: String,
    val metadataJson: String,
    val recipeJson: String?,
    val recipeSha256: String,
    val isDownloadedOffline: Boolean,
    val updatedAt: String,
    val syncedAtEpochMs: Long
)

@Entity(tableName = "processing_history")
data class ProcessingHistoryEntity(
    @PrimaryKey val runId: String,
    val apkAnalysisId: String,
    val sourceFileName: String,
    val sourcePackageName: String?,
    val modificationId: String,
    val modificationTitle: String,
    val statusType: String,
    val isSimulated: Boolean,
    val resultJson: String,
    val finishedAtEpochMs: Long
)

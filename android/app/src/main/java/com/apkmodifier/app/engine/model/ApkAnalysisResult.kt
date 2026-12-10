package com.apkmodifier.app.engine.model

import kotlinx.serialization.Serializable

@Serializable
enum class ApkAnalysisStatus {
    ANALYZED,
    PARTIAL,
    INVALID_ARCHIVE,
    ERROR
}

@Serializable
data class ApkSignatureInfo(
    val isSigned: Boolean,
    val schemeSummary: String,
    val certSha256: String? = null,
    val certSubject: String? = null,
    val issuer: String? = null,
    val certificateCount: Int = 0
)

@Serializable
data class ApkAnalysisResult(
    val id: String,
    val fileName: String,
    val localFilePath: String?,
    val sourceUri: String?,
    val fileSizeBytes: Long,
    val fileSha256: String?,
    val packageName: String?,
    val appLabel: String?,
    val versionName: String?,
    val versionCode: Long?,
    val minSdk: Int?,
    val targetSdk: Int?,
    val signatureInfo: ApkSignatureInfo,
    val hasAndroidManifest: Boolean,
    val hasResourcesArsc: Boolean,
    val dexCount: Int,
    val archiveEntryCount: Int,
    val nativeAbis: List<String>,
    val permissions: List<String>,
    val status: ApkAnalysisStatus,
    val errorMessage: String? = null,
    val analyzedAtEpochMs: Long
)

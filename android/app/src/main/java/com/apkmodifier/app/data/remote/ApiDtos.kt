package com.apkmodifier.app.data.remote

import com.apkmodifier.app.engine.model.ModificationMetadata
import kotlinx.serialization.Serializable

@Serializable
data class ApiMetaDto(
    val apiVersion: String = "1.0.0",
    val catalogVersion: String = "unknown",
    val generatedAt: String = ""
)

@Serializable
data class ApiErrorDto(
    val code: String = "UNKNOWN",
    val message: String = "Unexpected server error"
)

@Serializable
data class ApiEnvelope<T>(
    val success: Boolean,
    val data: T? = null,
    val meta: ApiMetaDto? = null,
    val error: ApiErrorDto? = null
)

@Serializable
data class CatalogResponseDto(
    val total: Int,
    val items: List<ModificationMetadata>
)

@Serializable
data class CompatibilityEvaluationItemDto(
    val modificationId: String,
    val title: String,
    val status: String,
    val compatible: Boolean,
    val supportedVersionsLabel: String
)

@Serializable
data class CompatibilityCheckRequestDto(
    val packageName: String,
    val versionCode: Long? = null,
    val minSdk: Int? = null
)

@Serializable
data class CompatibilityCheckResponseDto(
    val packageName: String,
    val versionCode: Long? = null,
    val minSdk: Int? = null,
    val compatibleCount: Int,
    val evaluations: List<CompatibilityEvaluationItemDto>
)

@Serializable
data class UpdatesResponseDto(
    val catalogUpdateAvailable: Boolean,
    val latestCatalogVersion: String,
    val totalRecipes: Int,
    val updatedModificationIds: List<String>,
    val appUpdateAvailable: Boolean,
    val forceUpdateRequired: Boolean,
    val latestAppVersionCode: Int,
    val latestAppVersionName: String,
    val apkDownloadUrl: String? = null,
    val apkSha256: String? = null,
    val apkSizeBytes: Long? = null,
    val releaseNotes: String? = null
)

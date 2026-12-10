package com.apkmodifier.app.engine.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class ModificationCategory {
    @SerialName("ui_theming")
    UI_THEMING,

    @SerialName("localization")
    LOCALIZATION,

    @SerialName("layout_ux")
    LAYOUT_UX,

    @SerialName("developer_tools")
    DEVELOPER_TOOLS,

    @SerialName("utilities")
    UTILITIES,

    @SerialName("performance")
    PERFORMANCE
}

@Serializable
data class PreviewCardSpec(
    val title: String,
    val subtitle: String,
    val beforeLabel: String,
    val afterLabel: String,
    val accentHex: String
)

@Serializable
data class CompatibilityRules(
    val targetPackages: List<String> = listOf("*"),
    val minVersionCode: Long? = null,
    val maxVersionCode: Long? = null,
    val supportedVersionsLabel: String = "Any compatible Android build",
    val minAndroidSdk: Int = 26,
    val requiresResourcesArsc: Boolean = false,
    val requiresDex: Boolean = false,
    val requiredFiles: List<String> = listOf("AndroidManifest.xml")
)

@Serializable
sealed interface RecipeOperation {
    val targetPath: String
    val description: String

    @Serializable
    @SerialName("XML_EDIT")
    data class XmlEdit(
        override val targetPath: String,
        val nodePath: String,
        val attribute: String,
        val newValue: String,
        override val description: String
    ) : RecipeOperation

    @Serializable
    @SerialName("RESOURCE_REPLACE")
    data class ResourceReplace(
        override val targetPath: String,
        val resourceType: String,
        val resourceKey: String,
        val payloadPreview: String,
        override val description: String
    ) : RecipeOperation

    @Serializable
    @SerialName("MANIFEST_EDIT")
    data class ManifestEdit(
        override val targetPath: String = "AndroidManifest.xml",
        val elementTag: String,
        val attribute: String,
        val value: String,
        override val description: String
    ) : RecipeOperation

    @Serializable
    @SerialName("SMALI_PATCH")
    data class SmaliPatch(
        override val targetPath: String,
        val methodSignature: String,
        val findPattern: String,
        val replaceWith: String,
        override val description: String
    ) : RecipeOperation

    @Serializable
    @SerialName("ASSET_REPLACE")
    data class AssetReplace(
        override val targetPath: String,
        val expectedAssetSha256: String,
        val mimeType: String,
        override val description: String
    ) : RecipeOperation
}

@Serializable
data class ModificationMetadata(
    val id: String,
    val slug: String,
    val title: String,
    val summary: String,
    val description: String,
    val category: ModificationCategory,
    val version: String,
    val author: String,
    val isFeatured: Boolean,
    val tags: List<String>,
    val compatibility: CompatibilityRules,
    val dependencies: List<String>,
    val expectedChanges: List<String>,
    val warnings: List<String>,
    val limitations: List<String>,
    val tutorialUrl: String? = null,
    val tutorialStatus: String = "PENDING_PHASE_2",
    val previewScreenshots: List<PreviewCardSpec> = emptyList(),
    val recipeSha256: String,
    val updatedAt: String
)

@Serializable
data class ModificationRecipe(
    val schemaVersion: Int = 1,
    val modificationId: String,
    val recipeVersion: String,
    val engineMinVersion: Int = 1,
    val sha256: String,
    val compatibility: CompatibilityRules,
    val operations: List<RecipeOperation>,
    val requiredDependencies: List<String> = emptyList(),
    val verificationChecks: List<String> = emptyList()
)

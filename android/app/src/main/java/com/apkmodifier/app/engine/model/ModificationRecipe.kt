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
enum class ParameterInputType {
    @SerialName("text")
    TEXT,

    @SerialName("color_hex")
    COLOR_HEX,

    @SerialName("image_asset")
    IMAGE_ASSET,

    @SerialName("boolean")
    BOOLEAN,

    @SerialName("select")
    SELECT
}

@Serializable
data class RecipeParameterSpec(
    val key: String,
    val label: String,
    val type: ParameterInputType,
    val defaultValue: String,
    val helperText: String? = null,
    val required: Boolean = true,
    val options: List<String> = emptyList()
)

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
enum class DexTemplateId {
    @SerialName("STARTUP_TOAST")
    STARTUP_TOAST,

    @SerialName("VPN_GUARD_PROVIDER")
    VPN_GUARD_PROVIDER,

    @SerialName("ENV_HARDENING_PROVIDER")
    ENV_HARDENING_PROVIDER,

    @SerialName("CAPTURE_GUARD_DIALOG")
    CAPTURE_GUARD_DIALOG
}

@Serializable
enum class ManifestComponentType {
    @SerialName("provider")
    PROVIDER,

    @SerialName("uses-permission")
    USES_PERMISSION,

    @SerialName("queries-package")
    QUERIES_PACKAGE
}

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
    @SerialName("XML_INSERT")
    data class XmlInsert(
        override val targetPath: String,
        val parentPath: String,
        val afterId: String? = null,
        val xmlSnippet: String,
        val ensureResourceIds: List<String> = emptyList(),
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
    @SerialName("RESOURCE_OBFUSCATE")
    data class ResourceObfuscate(
        override val targetPath: String = "resources.arsc",
        val prefix: String = "am_",
        val renameFiles: Boolean = false,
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
    @SerialName("MANIFEST_ADD_COMPONENT")
    data class ManifestAddComponent(
        override val targetPath: String = "AndroidManifest.xml",
        val componentType: ManifestComponentType,
        val componentName: String,
        val authorities: String? = null,
        val exported: Boolean = false,
        val initOrder: Int? = null,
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
    @SerialName("DEX_INJECT")
    data class DexInject(
        override val targetPath: String = "classes.dex",
        val templateId: DexTemplateId,
        val hookTarget: String,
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
    val tutorialStatus: String = "AVAILABLE",
    val previewScreenshots: List<PreviewCardSpec> = emptyList(),
    val parameters: List<RecipeParameterSpec> = emptyList(),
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
    val parameters: List<RecipeParameterSpec> = emptyList(),
    val requiredDependencies: List<String> = emptyList(),
    val verificationChecks: List<String> = emptyList()
)

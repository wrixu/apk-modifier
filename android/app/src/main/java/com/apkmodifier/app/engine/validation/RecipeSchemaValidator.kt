package com.apkmodifier.app.engine.validation

import com.apkmodifier.app.engine.model.ModificationRecipe
import com.apkmodifier.app.engine.model.RecipeOperation

sealed interface RecipeValidationResult {
    data object Valid : RecipeValidationResult
    data class Invalid(val reasons: List<String>) : RecipeValidationResult
}

object RecipeSchemaValidator {

    private const val SUPPORTED_SCHEMA_VERSION = 1
    private const val MAX_OPERATIONS = 50
    private val ID_REGEX = Regex("^[a-z0-9][a-z0-9-]{1,62}[a-z0-9]$")
    private val SHA256_REGEX = Regex("^[a-fA-F0-9]{64}$")

    private val FORBIDDEN_EXECUTION_PATTERNS = listOf(
        "runtime.getruntime",
        "processbuilder",
        "/system/bin/",
        "/bin/sh",
        "su -c",
        "dexclassloader",
        "eval("
    )

    private val FORBIDDEN_BYPASS_KEYWORDS = listOf(
        "billingclient",
        "inapppurchase",
        "play_billing_bypass",
        "drm_bypass",
        "license_bypass",
        "auth_bypass",
        "signature_spoof"
    )

    fun validate(recipe: ModificationRecipe): RecipeValidationResult {
        val errors = mutableListOf<String>()

        if (recipe.schemaVersion != SUPPORTED_SCHEMA_VERSION) {
            errors += "Unsupported schema version ${recipe.schemaVersion}; expected $SUPPORTED_SCHEMA_VERSION."
        }
        if (recipe.engineMinVersion < 1) {
            errors += "Invalid engineMinVersion: ${recipe.engineMinVersion}."
        }
        if (!ID_REGEX.matches(recipe.modificationId)) {
            errors += "Invalid modificationId format: '${recipe.modificationId}'."
        }
        if (recipe.sha256.isNotBlank() && !SHA256_REGEX.matches(recipe.sha256)) {
            errors += "Invalid SHA-256 digest format in recipe."
        }
        if (recipe.operations.isEmpty()) {
            errors += "Recipe must declare at least one operation."
        } else if (recipe.operations.size > MAX_OPERATIONS) {
            errors += "Recipe exceeds maximum allowed operations ($MAX_OPERATIONS)."
        }

        recipe.operations.forEachIndexed { index, operation ->
            validateOperation(index, operation, errors)
        }

        return if (errors.isEmpty()) {
            RecipeValidationResult.Valid
        } else {
            RecipeValidationResult.Invalid(errors)
        }
    }

    private fun validateOperation(
        index: Int,
        operation: RecipeOperation,
        errors: MutableList<String>
    ) {
        val prefix = "Operation[$index]"
        val path = operation.targetPath

        if (!isSafeRelativeArchivePath(path)) {
            errors += "$prefix has unsafe targetPath: '$path'."
            return
        }

        when (operation) {
            is RecipeOperation.XmlEdit -> {
                if (!path.startsWith("res/") || !path.endsWith(".xml")) {
                    errors += "$prefix XML_EDIT targetPath must be inside res/ and end with .xml."
                }
                checkPayloadSafety(prefix, "${operation.nodePath} ${operation.attribute} ${operation.newValue}", errors)
            }
            is RecipeOperation.ResourceReplace -> {
                if (!path.startsWith("res/")) {
                    errors += "$prefix RESOURCE_REPLACE targetPath must start with res/."
                }
                checkPayloadSafety(prefix, "${operation.resourceKey} ${operation.payloadPreview}", errors)
            }
            is RecipeOperation.ManifestEdit -> {
                if (path != "AndroidManifest.xml") {
                    errors += "$prefix MANIFEST_EDIT targetPath must be AndroidManifest.xml."
                }
                checkPayloadSafety(prefix, "${operation.elementTag} ${operation.attribute} ${operation.value}", errors)
            }
            is RecipeOperation.SmaliPatch -> {
                if (!path.startsWith("smali") || !path.endsWith(".smali")) {
                    errors += "$prefix SMALI_PATCH targetPath must start with smali and end with .smali."
                }
                checkPayloadSafety(prefix, "${operation.methodSignature} ${operation.findPattern} ${operation.replaceWith}", errors)
            }
            is RecipeOperation.AssetReplace -> {
                if (!path.startsWith("assets/")) {
                    errors += "$prefix ASSET_REPLACE targetPath must start with assets/."
                }
                if (!SHA256_REGEX.matches(operation.expectedAssetSha256)) {
                    errors += "$prefix ASSET_REPLACE requires a valid SHA-256 asset checksum."
                }
            }
        }
    }

    fun isSafeRelativeArchivePath(path: String): Boolean {
        if (path.isBlank()) return false
        if (path.startsWith("/") || path.startsWith("\\")) return false
        if (path.contains("..") || path.contains("\\") || path.contains("\u0000") || path.contains(":")) {
            return false
        }
        return true
    }

    private fun checkPayloadSafety(
        prefix: String,
        content: String,
        errors: MutableList<String>
    ) {
        val normalized = content.lowercase()
        FORBIDDEN_EXECUTION_PATTERNS.forEach { pattern ->
            if (normalized.contains(pattern)) {
                errors += "$prefix rejected forbidden dynamic execution pattern '$pattern'."
            }
        }
        FORBIDDEN_BYPASS_KEYWORDS.forEach { keyword ->
            if (normalized.contains(keyword)) {
                errors += "$prefix rejected prohibited security/DRM/billing bypass target '$keyword'."
            }
        }
    }
}

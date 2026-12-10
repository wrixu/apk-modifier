package com.apkmodifier.app.engine.validation

import com.apkmodifier.app.engine.model.ModificationRecipe
import com.apkmodifier.app.engine.model.RecipeOperation

sealed interface RecipeValidationResult {
    data object Valid : RecipeValidationResult
    data class Invalid(val reasons: List<String>) : RecipeValidationResult
}

object RecipeSchemaValidator {

    private val SUPPORTED_SCHEMA_VERSIONS = 1..2
    private const val MAX_OPERATIONS = 50
    private val ID_REGEX = Regex("^[a-z0-9][a-z0-9-]{1,62}[a-z0-9]$")
    private val SHA256_REGEX = Regex("^[a-fA-F0-9]{64}$")
    private val OBFUSCATE_PREFIX_REGEX = Regex("^[a-zA-Z_][a-zA-Z0-9_]{0,15}$")
    private val DEX_PATH_REGEX = Regex("^classes[0-9]*\\.dex$")
    private val PARAM_KEY_REGEX = Regex("^[a-z][a-z0-9_]{1,40}$")

    private val FORBIDDEN_EXECUTION_PATTERNS = listOf(
        "runtime.getruntime",
        "processbuilder",
        "/system/bin/",
        "/bin/sh",
        "su -c",
        "dexclassloader",
        "eval(",
        "<script",
        "javascript:"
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

        if (recipe.schemaVersion !in SUPPORTED_SCHEMA_VERSIONS) {
            errors += "Unsupported schema version ${recipe.schemaVersion}; expected 1 or 2."
        }
        if (recipe.engineMinVersion !in 1..2) {
            errors += "Unsupported engineMinVersion: ${recipe.engineMinVersion}."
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

        recipe.parameters.forEachIndexed { idx, param ->
            if (!PARAM_KEY_REGEX.matches(param.key)) {
                errors += "Parameter[$idx] invalid key '${param.key}'."
            }
            checkPayloadSafety("Parameter[$idx]", "${param.label} ${param.defaultValue}", errors)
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
            is RecipeOperation.XmlInsert -> {
                if (!path.startsWith("res/") || !path.endsWith(".xml")) {
                    errors += "$prefix XML_INSERT targetPath must be inside res/ and end with .xml."
                }
                if (operation.xmlSnippet.isBlank() || operation.xmlSnippet.length > 4096) {
                    errors += "$prefix XML_INSERT snippet length out of allowed range."
                }
                checkPayloadSafety(prefix, "${operation.parentPath} ${operation.xmlSnippet}", errors)
            }
            is RecipeOperation.ResourceReplace -> {
                if (!path.startsWith("res/")) {
                    errors += "$prefix RESOURCE_REPLACE targetPath must start with res/."
                }
                checkPayloadSafety(prefix, "${operation.resourceKey} ${operation.payloadPreview}", errors)
            }
            is RecipeOperation.ResourceObfuscate -> {
                if (path != "resources.arsc") {
                    errors += "$prefix RESOURCE_OBFUSCATE targetPath must be resources.arsc."
                }
                if (!OBFUSCATE_PREFIX_REGEX.matches(operation.prefix)) {
                    errors += "$prefix RESOURCE_OBFUSCATE invalid identifier prefix '${operation.prefix}'."
                }
            }
            is RecipeOperation.ManifestEdit -> {
                if (path != "AndroidManifest.xml") {
                    errors += "$prefix MANIFEST_EDIT targetPath must be AndroidManifest.xml."
                }
                checkPayloadSafety(prefix, "${operation.elementTag} ${operation.attribute} ${operation.value}", errors)
            }
            is RecipeOperation.ManifestAddComponent -> {
                if (path != "AndroidManifest.xml") {
                    errors += "$prefix MANIFEST_ADD_COMPONENT targetPath must be AndroidManifest.xml."
                }
                checkPayloadSafety(prefix, "${operation.componentName} ${operation.authorities.orEmpty()}", errors)
            }
            is RecipeOperation.SmaliPatch -> {
                if (!path.startsWith("smali") || !path.endsWith(".smali")) {
                    errors += "$prefix SMALI_PATCH targetPath must start with smali and end with .smali."
                }
                checkPayloadSafety(prefix, "${operation.methodSignature} ${operation.findPattern} ${operation.replaceWith}", errors)
            }
            is RecipeOperation.DexInject -> {
                if (!DEX_PATH_REGEX.matches(path)) {
                    errors += "$prefix DEX_INJECT targetPath must match classes[N].dex."
                }
                checkPayloadSafety(prefix, operation.hookTarget, errors)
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

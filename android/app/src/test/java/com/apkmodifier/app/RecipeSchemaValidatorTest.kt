package com.apkmodifier.app

import com.apkmodifier.app.engine.model.CompatibilityRules
import com.apkmodifier.app.engine.model.ModificationRecipe
import com.apkmodifier.app.engine.model.RecipeOperation
import com.apkmodifier.app.engine.validation.RecipeSchemaValidator
import com.apkmodifier.app.engine.validation.RecipeValidationResult
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeSchemaValidatorTest {

    private fun validBaseRecipe(ops: List<RecipeOperation>) = ModificationRecipe(
        schemaVersion = 1,
        modificationId = "valid-test-recipe",
        recipeVersion = "1.0.0",
        engineMinVersion = 1,
        sha256 = "a".repeat(64),
        compatibility = CompatibilityRules(),
        operations = ops
    )

    @Test
    fun `accepts valid declarative recipe operations`() {
        val recipe = validBaseRecipe(
            listOf(
                RecipeOperation.ManifestEdit(
                    elementTag = "application",
                    attribute = "android:supportsRtl",
                    value = "true",
                    description = "Enable RTL"
                ),
                RecipeOperation.XmlEdit(
                    targetPath = "res/values/styles.xml",
                    nodePath = "/resources/style",
                    attribute = "android:layoutDirection",
                    newValue = "locale",
                    description = "Locale layout direction"
                ),
                RecipeOperation.AssetReplace(
                    targetPath = "assets/reader.css",
                    expectedAssetSha256 = "b".repeat(64),
                    mimeType = "text/css",
                    description = "Replace reader CSS"
                )
            )
        )
        assertTrue(RecipeSchemaValidator.validate(recipe) is RecipeValidationResult.Valid)
    }

    @Test
    fun `rejects path traversal and unsafe target paths`() {
        val recipe = validBaseRecipe(
            listOf(
                RecipeOperation.XmlEdit(
                    targetPath = "res/../../etc/passwd.xml",
                    nodePath = "/root",
                    attribute = "value",
                    newValue = "x",
                    description = "Traversal attempt"
                )
            )
        )
        assertTrue(RecipeSchemaValidator.validate(recipe) is RecipeValidationResult.Invalid)
    }

    @Test
    fun `rejects arbitrary dynamic execution payloads`() {
        val recipe = validBaseRecipe(
            listOf(
                RecipeOperation.SmaliPatch(
                    targetPath = "smali/com/example/Util.smali",
                    methodSignature = "run()V",
                    findPattern = "nop",
                    replaceWith = "Runtime.getRuntime().exec(\"/bin/sh\")",
                    description = "Unsafe exec"
                )
            )
        )
        assertTrue(RecipeSchemaValidator.validate(recipe) is RecipeValidationResult.Invalid)
    }

    @Test
    fun `rejects prohibited security and billing bypass targets`() {
        val recipe = validBaseRecipe(
            listOf(
                RecipeOperation.SmaliPatch(
                    targetPath = "smali/com/example/Check.smali",
                    methodSignature = "verify()Z",
                    findPattern = "BillingClient",
                    replaceWith = "const/4 v0, 0x1",
                    description = "Prohibited target"
                )
            )
        )
        assertTrue(RecipeSchemaValidator.validate(recipe) is RecipeValidationResult.Invalid)
    }

    @Test
    fun `rejects unsupported schema version and empty operations`() {
        val badVersion = validBaseRecipe(
            listOf(
                RecipeOperation.ManifestEdit(
                    elementTag = "application",
                    attribute = "android:label",
                    value = "QA",
                    description = "Label"
                )
            )
        ).copy(schemaVersion = 99)
        assertTrue(RecipeSchemaValidator.validate(badVersion) is RecipeValidationResult.Invalid)

        val emptyOps = validBaseRecipe(emptyList())
        assertTrue(RecipeSchemaValidator.validate(emptyOps) is RecipeValidationResult.Invalid)
    }

    @Test
    fun `validates new declarative Phase 2 operations and rejects script injection`() {
        val validPhase2 = validBaseRecipe(
            listOf(
                RecipeOperation.XmlInsert(
                    targetPath = "res/layout/exo_playback_control_view.xml",
                    parentPath = "LinearLayout",
                    afterId = "exo_play",
                    xmlSnippet = "<ImageButton android:id=\"@id/exo_rew\" />",
                    description = "Insert rewind button"
                ),
                RecipeOperation.ResourceObfuscate(
                    targetPath = "resources.arsc",
                    prefix = "am_",
                    renameFiles = false,
                    description = "Obfuscate ARSC keys"
                ),
                RecipeOperation.DexInject(
                    targetPath = "classes.dex",
                    templateId = com.apkmodifier.app.engine.model.DexTemplateId.STARTUP_TOAST,
                    hookTarget = "launcher_or_application",
                    description = "Startup toast"
                ),
                RecipeOperation.ManifestAddComponent(
                    componentType = com.apkmodifier.app.engine.model.ManifestComponentType.QUERIES_PACKAGE,
                    componentName = "com.guoshi.httpcanary",
                    description = "Add HttpCanary package query"
                ),
                RecipeOperation.DexInject(
                    targetPath = "classes.dex",
                    templateId = com.apkmodifier.app.engine.model.DexTemplateId.CAPTURE_GUARD_DIALOG,
                    hookTarget = "empezar_or_launcher",
                    description = "Capture guard dialog"
                )
            )
        )
        assertTrue(RecipeSchemaValidator.validate(validPhase2) is RecipeValidationResult.Valid)

        val scriptAttempt = validBaseRecipe(
            listOf(
                RecipeOperation.XmlInsert(
                    targetPath = "res/layout/test.xml",
                    parentPath = "root",
                    xmlSnippet = "<script>alert(1)</script>",
                    description = "Script injection"
                )
            )
        )
        assertTrue(RecipeSchemaValidator.validate(scriptAttempt) is RecipeValidationResult.Invalid)
    }
}

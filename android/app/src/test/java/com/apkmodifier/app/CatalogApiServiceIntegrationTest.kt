package com.apkmodifier.app

import com.apkmodifier.app.data.remote.CompatibilityCheckRequestDto
import com.apkmodifier.app.data.remote.NetworkClientFactory
import com.apkmodifier.app.engine.model.RecipeOperation
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CatalogApiServiceIntegrationTest {

    private lateinit var server: MockWebServer

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun teardown() {
        server.shutdown()
    }

    @Test
    fun `deserializes catalog and polymorphic recipe operations from REST API`() = runTest {
        val recipePayload = """
            {
              "success": true,
              "data": {
                "schemaVersion": 1,
                "modificationId": "rtl-arabic-layout-enabler",
                "recipeVersion": "1.2.0",
                "engineMinVersion": 1,
                "sha256": "${"a".repeat(64)}",
                "compatibility": {
                  "targetPackages": ["*"],
                  "minVersionCode": null,
                  "maxVersionCode": null,
                  "supportedVersionsLabel": "Any Android app",
                  "minAndroidSdk": 26,
                  "requiresResourcesArsc": true,
                  "requiresDex": false,
                  "requiredFiles": ["AndroidManifest.xml"]
                },
                "operations": [
                  {
                    "type": "MANIFEST_EDIT",
                    "targetPath": "AndroidManifest.xml",
                    "elementTag": "application",
                    "attribute": "android:supportsRtl",
                    "value": "true",
                    "description": "Enable RTL"
                  },
                  {
                    "type": "XML_EDIT",
                    "targetPath": "res/values/styles.xml",
                    "nodePath": "/resources/style",
                    "attribute": "android:layoutDirection",
                    "newValue": "locale",
                    "description": "Set locale direction"
                  }
                ],
                "requiredDependencies": ["AAPT2"],
                "verificationChecks": ["Manifest check"]
              },
              "meta": {
                "apiVersion": "1.0.0",
                "catalogVersion": "2026.12.1",
                "generatedAt": "2026-12-10T15:00:00Z"
              },
              "error": null
            }
        """.trimIndent()

        server.enqueue(MockResponse().setResponseCode(200).setBody(recipePayload))

        val api = NetworkClientFactory.createCatalogApi(
            baseUrl = server.url("/").toString(),
            okHttpClient = OkHttpClient()
        )
        val response = api.getModificationRecipe("rtl-arabic-layout-enabler")

        assertTrue(response.success)
        val recipe = response.data!!
        assertEquals(2, recipe.operations.size)
        assertTrue(recipe.operations[0] is RecipeOperation.ManifestEdit)
        assertTrue(recipe.operations[1] is RecipeOperation.XmlEdit)
    }

    @Test
    fun `posts compatibility check payload cleanly`() = runTest {
        val compatJson = """
            {
              "success": true,
              "data": {
                "packageName": "org.fossify.musicplayer",
                "versionCode": 120,
                "minSdk": 26,
                "compatibleCount": 7,
                "evaluations": []
              },
              "meta": {
                "apiVersion": "1.0.0",
                "catalogVersion": "2026.12.1",
                "generatedAt": "2026-12-10T15:00:00Z"
              },
              "error": null
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(compatJson))

        val api = NetworkClientFactory.createCatalogApi(
            baseUrl = server.url("/").toString(),
            okHttpClient = OkHttpClient()
        )
        val resp = api.checkCompatibility(
            CompatibilityCheckRequestDto("org.fossify.musicplayer", 120L, 26)
        )
        assertTrue(resp.success)
        assertEquals(7, resp.data?.compatibleCount)
        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertTrue(recorded.path!!.endsWith("api/v1/compatibility"))
    }

    @Test
    fun `deserializes Phase 2 parameters, XML_INSERT, DEX_INJECT, and RESOURCE_OBFUSCATE`() = runTest {
        val phase2Payload = """
            {
              "success": true,
              "data": {
                "schemaVersion": 1,
                "modificationId": "exoplayer-controlbar-logo",
                "recipeVersion": "2.0.0",
                "engineMinVersion": 2,
                "sha256": "${"b".repeat(64)}",
                "compatibility": {
                  "targetPackages": ["*"],
                  "supportedVersionsLabel": "Any ExoPlayer build",
                  "minAndroidSdk": 26,
                  "requiresResourcesArsc": true,
                  "requiresDex": false,
                  "requiredFiles": ["AndroidManifest.xml", "resources.arsc"]
                },
                "parameters": [
                  {
                    "key": "logo_image",
                    "label": "Control Bar Icon (PNG)",
                    "type": "image_asset",
                    "defaultValue": "BUILTIN_WATERMARK_BADGE",
                    "helperText": "Select PNG logo",
                    "required": false,
                    "options": []
                  }
                ],
                "operations": [
                  {
                    "type": "XML_INSERT",
                    "targetPath": "res/layout/exo_playback_control_view.xml",
                    "parentPath": "LinearLayout",
                    "afterId": "exo_pause",
                    "xmlSnippet": "<ImageView android:src=\"@drawable/am_bar_logo\" />",
                    "ensureResourceIds": ["drawable:am_bar_logo"],
                    "description": "Insert bar logo"
                  },
                  {
                    "type": "DEX_INJECT",
                    "targetPath": "classes.dex",
                    "templateId": "STARTUP_TOAST",
                    "hookTarget": "launcher_or_application",
                    "description": "Inject toast"
                  },
                  {
                    "type": "RESOURCE_OBFUSCATE",
                    "targetPath": "resources.arsc",
                    "prefix": "am_",
                    "renameFiles": false,
                    "description": "Obfuscate ARSC"
                  }
                ]
              },
              "meta": {
                "apiVersion": "2.0.0",
                "catalogVersion": "2026.12.2",
                "generatedAt": "2026-12-10T17:00:00Z"
              },
              "error": null
            }
        """.trimIndent()

        server.enqueue(MockResponse().setResponseCode(200).setBody(phase2Payload))

        val api = NetworkClientFactory.createCatalogApi(
            baseUrl = server.url("/").toString(),
            okHttpClient = OkHttpClient()
        )
        val resp = api.getModificationRecipe("exoplayer-controlbar-logo")
        assertTrue(resp.success)
        val recipe = resp.data!!
        assertEquals(1, recipe.parameters.size)
        assertEquals(3, recipe.operations.size)
        assertTrue(recipe.operations[0] is RecipeOperation.XmlInsert)
        assertTrue(recipe.operations[1] is RecipeOperation.DexInject)
        assertTrue(recipe.operations[2] is RecipeOperation.ResourceObfuscate)
    }

    @Test
    fun `deserializes self-update APK metadata from updates endpoint`() = runTest {
        val updatesJson = """
            {
              "success": true,
              "data": {
                "catalogUpdateAvailable": true,
                "latestCatalogVersion": "2026.12.5",
                "totalRecipes": 17,
                "updatedModificationIds": ["capture-tool-blocker-dialog"],
                "appUpdateAvailable": true,
                "forceUpdateRequired": false,
                "latestAppVersionCode": 5,
                "latestAppVersionName": "2.3.0",
                "apkDownloadUrl": "https://github.com/wrixu/apk-modifier/releases/download/v2.3.0/apk-modifier-v2.3.0.apk",
                "apkSha256": "${"c".repeat(64)}",
                "apkSizeBytes": 30702878,
                "releaseNotes": "In-app self-update enabled"
              },
              "meta": {
                "apiVersion": "2.0.0",
                "catalogVersion": "2026.12.5",
                "generatedAt": "2026-12-10T21:00:00Z"
              },
              "error": null
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(updatesJson))

        val api = NetworkClientFactory.createCatalogApi(
            baseUrl = server.url("/").toString(),
            okHttpClient = OkHttpClient()
        )
        val resp = api.checkUpdates(appVersionCode = 4, catalogVersion = "2026.12.4")
        assertTrue(resp.success)
        val data = resp.data!!
        assertTrue(data.appUpdateAvailable)
        assertEquals(5, data.latestAppVersionCode)
        assertEquals("2.3.0", data.latestAppVersionName)
        assertEquals("https://github.com/wrixu/apk-modifier/releases/download/v2.3.0/apk-modifier-v2.3.0.apk", data.apkDownloadUrl)
        assertEquals("c".repeat(64), data.apkSha256)
        assertEquals(30702878L, data.apkSizeBytes)
        assertEquals("In-app self-update enabled", data.releaseNotes)
    }
}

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
}

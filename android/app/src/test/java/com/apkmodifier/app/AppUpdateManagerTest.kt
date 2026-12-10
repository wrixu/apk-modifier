package com.apkmodifier.app

import android.content.Context
import android.content.ContextWrapper
import com.apkmodifier.app.core.security.SafeFileHandler
import com.apkmodifier.app.core.updater.AppUpdateManager
import com.apkmodifier.app.core.updater.AppUpdateStatus
import com.apkmodifier.app.core.updater.AvailableAppUpdate
import com.apkmodifier.app.data.local.prefs.UserPreferences
import com.apkmodifier.app.engine.impl.ApkArchiveInspector
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class AppUpdateManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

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

    private fun buildMinimalValidApkBytes(): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zos.write(byteArrayOf(0x03, 0x00, 0x08, 0x00, 0x01, 0x02, 0x03, 0x04))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("classes.dex"))
            zos.write(byteArrayOf(0x64, 0x65, 0x78, 0x0A))
            zos.closeEntry()
        }
        return baos.toByteArray()
    }

    private fun stubContext(filesRoot: File, cacheRoot: File): Context {
        return object : ContextWrapper(null) {
            override fun getFilesDir(): File = filesRoot
            override fun getCacheDir(): File = cacheRoot
            override fun getPackageName(): String = "com.apkmodifier.app.debug"
        }
    }

    private fun createManager(
        ctx: Context,
        safeHandler: SafeFileHandler,
        baseUrl: String,
        currentCode: Int = 4
    ): AppUpdateManager {
        return AppUpdateManager(
            context = ctx,
            safeFileHandler = safeHandler,
            okHttpClient = OkHttpClient(),
            preferencesProvider = { UserPreferences(apiBaseUrl = baseUrl, catalogVersion = "2026.12.4") },
            isConnectedProvider = { true },
            currentVersionCode = currentCode,
            currentVersionName = "2.2.0"
        )
    }

    @Test
    fun `rejects non-https download url cleanly without writing files`() = runTest {
        val root = tempFolder.newFolder("upd_http")
        val ctx = stubContext(File(root, "files").apply { mkdirs() }, File(root, "cache").apply { mkdirs() })
        val safeHandler = SafeFileHandler(ctx)
        val manager = createManager(ctx, safeHandler, "https://example.com/")

        val insecureUpdate = AvailableAppUpdate(
            latestVersionCode = 5,
            latestVersionName = "2.3.0",
            downloadUrl = "http://insecure.example.com/app.apk",
            expectedSha256 = "a".repeat(64),
            sizeBytes = 1024L,
            releaseNotes = null,
            forceRequired = false
        )
        manager.downloadUpdate(insecureUpdate)
        val st = manager.status.value
        assertTrue(st is AppUpdateStatus.Error)
        assertTrue((st as AppUpdateStatus.Error).message.contains("HTTPS"))
        assertTrue(safeHandler.updatesDir.listFiles().isNullOrEmpty())
    }

    @Test
    fun `verifies valid APK archive and matching SHA-256 while rejecting tampered digests`() {
        val root = tempFolder.newFolder("upd_verify")
        val ctx = stubContext(File(root, "files").apply { mkdirs() }, File(root, "cache").apply { mkdirs() })
        val safeHandler = SafeFileHandler(ctx)
        val manager = createManager(ctx, safeHandler, "https://example.com/")

        val apkBytes = buildMinimalValidApkBytes()
        val expectedHash = ApkArchiveInspector.sha256Bytes(apkBytes)

        val partFile = File(safeHandler.updatesDir, "test_v5.apk.part").apply { writeBytes(apkBytes) }
        val destFile = File(safeHandler.updatesDir, "apk_modifier_v5.apk")

        val validUpdate = AvailableAppUpdate(
            latestVersionCode = 5,
            latestVersionName = "2.3.0",
            downloadUrl = "https://github.com/wrixu/apk-modifier/releases/download/v2.3.0/app.apk",
            expectedSha256 = expectedHash,
            sizeBytes = apkBytes.size.toLong(),
            releaseNotes = "Self-update support",
            forceRequired = false
        )

        val committedHash = manager.verifyAndCommitApk(partFile, destFile, validUpdate)
        assertEquals(expectedHash, committedHash)
        assertTrue(destFile.exists())

        val badPart = File(safeHandler.updatesDir, "bad.apk.part").apply { writeBytes(apkBytes) }
        val mismatchUpdate = validUpdate.copy(expectedSha256 = "f".repeat(64))
        val thrown = runCatching {
            manager.verifyAndCommitApk(badPart, File(safeHandler.updatesDir, "bad_dest.apk"), mismatchUpdate)
        }.exceptionOrNull()
        assertTrue(thrown != null && thrown.message!!.contains("checksum mismatch"))
    }

    @Test
    fun `checkForUpdates parses release metadata cleanly and detects UpToDate vs UpdateAvailable`() = runTest {
        val root = tempFolder.newFolder("upd_check")
        val ctx = stubContext(File(root, "files").apply { mkdirs() }, File(root, "cache").apply { mkdirs() })
        val safeHandler = SafeFileHandler(ctx)

        val payload = """
            {
              "success": true,
              "data": {
                "catalogUpdateAvailable": false,
                "latestCatalogVersion": "2026.12.5",
                "totalRecipes": 17,
                "updatedModificationIds": ["capture-tool-blocker-dialog"],
                "appUpdateAvailable": true,
                "forceUpdateRequired": false,
                "latestAppVersionCode": 5,
                "latestAppVersionName": "2.3.0",
                "apkDownloadUrl": "https://github.com/wrixu/apk-modifier/releases/download/v2.3.0/apk-modifier.apk",
                "apkSha256": "${"a".repeat(64)}",
                "apkSizeBytes": 30702878,
                "releaseNotes": "In-app updater"
              },
              "meta": {
                "apiVersion": "2.0.0",
                "catalogVersion": "2026.12.5",
                "generatedAt": "2026-12-10T21:00:00Z"
              },
              "error": null
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(payload))

        val manager = createManager(ctx, safeHandler, server.url("/").toString(), currentCode = 4)
        manager.checkForUpdates(manual = true)
        val st = manager.status.value
        assertTrue("Expected UpdateAvailable but got $st", st is AppUpdateStatus.UpdateAvailable)
        val avail = (st as AppUpdateStatus.UpdateAvailable).update
        assertEquals("2.3.0", avail.latestVersionName)
        assertEquals(30702878L, avail.sizeBytes)
        assertEquals("In-app updater", avail.releaseNotes)

        val upToDatePayload = payload.replace("\"appUpdateAvailable\": true", "\"appUpdateAvailable\": false")
        server.enqueue(MockResponse().setResponseCode(200).setBody(upToDatePayload))
        val upToDateManager = createManager(ctx, safeHandler, server.url("/").toString(), currentCode = 5)
        upToDateManager.checkForUpdates(manual = true)
        assertTrue(
            "Expected UpToDate but got ${upToDateManager.status.value}",
            upToDateManager.status.value is AppUpdateStatus.UpToDate
        )
    }
}

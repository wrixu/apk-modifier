package com.apkmodifier.app

import com.apkmodifier.app.engine.impl.ApkArchiveInspector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ApkArchiveInspectorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `inspects valid apk zip entries abis dex and signature files`() {
        val apkFile = tempFolder.newFile("sample.apk")
        ZipOutputStream(FileOutputStream(apkFile)).use { zos ->
            listOf(
                "AndroidManifest.xml" to byteArrayOf(1, 2, 3),
                "resources.arsc" to byteArrayOf(4, 5, 6),
                "classes.dex" to byteArrayOf(7, 8, 9),
                "classes2.dex" to byteArrayOf(10, 11),
                "lib/arm64-v8a/libcore.so" to byteArrayOf(12),
                "lib/armeabi-v7a/libcore.so" to byteArrayOf(13),
                "META-INF/CERT.RSA" to byteArrayOf(14)
            ).forEach { (name, bytes) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }

        val summary = ApkArchiveInspector.inspect(apkFile)
        assertTrue(summary.isValidZip)
        assertTrue(summary.hasAndroidManifest)
        assertTrue(summary.hasResourcesArsc)
        assertEquals(2, summary.dexCount)
        assertEquals(7, summary.archiveEntryCount)
        assertEquals(listOf("arm64-v8a", "armeabi-v7a"), summary.nativeAbis)
        assertTrue(summary.hasMetaInfSignatureFiles)
        assertNotNull(summary.fileSha256)
        assertEquals(64, summary.fileSha256?.length)
    }

    @Test
    fun `flags non-zip file cleanly`() {
        val badFile = File(tempFolder.root, "corrupt.apk").apply {
            writeText("not-a-zip-archive")
        }
        val summary = ApkArchiveInspector.inspect(badFile)
        assertFalse(summary.isValidZip)
    }
}

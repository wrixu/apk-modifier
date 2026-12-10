package com.apkmodifier.app.core.security

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class ImportedSafFile(
    val file: File,
    val originalDisplayName: String,
    val sizeBytes: Long
)

class SafeFileHandler(private val context: Context) {

    val importsDir: File
        get() = File(context.filesDir, "workspace/imports").apply { mkdirs() }

    val recipesDir: File
        get() = File(context.filesDir, "workspace/recipes").apply { mkdirs() }

    val processingTempDir: File
        get() = File(context.filesDir, "workspace/processing").apply { mkdirs() }

    val exportsDir: File
        get() = File(context.filesDir, "exports").apply { mkdirs() }

    val updatesDir: File
        get() = File(context.filesDir, "updates").apply { mkdirs() }

    val keystoreDir: File
        get() = File(context.filesDir, "keystore").apply { mkdirs() }

    val workbenchKeystoreFile: File
        get() = File(keystoreDir, "workbench_signer.p12")

    val stagedAssetsDir: File
        get() = File(context.filesDir, "workspace/staged_assets").apply { mkdirs() }

    val sharedReportsDir: File
        get() = File(context.cacheDir, "reports").apply { mkdirs() }

    fun createIsolatedRunDir(runId: String): File {
        val safeRunId = sanitizeFileName(runId).ifBlank { UUID.randomUUID().toString() }
        return File(processingTempDir, safeRunId).apply { mkdirs() }
    }

    suspend fun importApkFromUri(uri: Uri): Result<ImportedSafFile> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val displayName = queryDisplayName(resolver, uri) ?: "selected_package.apk"
            val sanitizedName = sanitizeApkFileName(displayName)
            val targetName = "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}_$sanitizedName"
            val destFile = File(importsDir, targetName)

            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
                    while (true) {
                        val count = input.read(buffer)
                        if (count <= 0) break
                        output.write(buffer, 0, count)
                    }
                    output.flush()
                }
            } ?: error("Unable to open selected APK stream from system picker.")

            if (!destFile.exists() || destFile.length() == 0L) {
                destFile.delete()
                error("Selected APK file is empty.")
            }

            ImportedSafFile(
                file = destFile,
                originalDisplayName = displayName,
                sizeBytes = destFile.length()
            )
        }
    }

    fun saveRecipeJson(modificationId: String, jsonContent: String): File {
        val safeId = sanitizeFileName(modificationId)
        val file = File(recipesDir, "$safeId.recipe.json")
        file.writeText(jsonContent, Charsets.UTF_8)
        return file
    }

    fun writeReportFile(fileName: String, content: String): File {
        val safeName = sanitizeFileName(fileName).ifBlank { "simulation_report.json" }
        val file = File(sharedReportsDir, safeName)
        file.writeText(content, Charsets.UTF_8)
        return file
    }

    suspend fun copyFileToSafUri(sourceFile: File, targetUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceFile.exists() && sourceFile.isFile) { "Source file does not exist." }
            context.contentResolver.openOutputStream(targetUri)?.use { output ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(output)
                }
                output.flush()
            } ?: error("Could not open destination output stream.")
        }
    }

    suspend fun writeBytesToSafUri(content: ByteArray, targetUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(targetUri)?.use { output ->
                output.write(content)
                output.flush()
            } ?: error("Could not open destination output stream.")
        }
    }

    fun computeDirectorySizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun clearDirectoryContents(dir: File, keepFilenames: Set<String> = emptySet()) {
        if (!dir.exists()) return
        dir.listFiles()?.forEach { child ->
            if (child.name !in keepFilenames) {
                child.deleteRecursively()
            }
        }
    }

    fun clearTempWorkspace(activeApkPath: String?) {
        clearDirectoryContents(processingTempDir)
        clearDirectoryContents(sharedReportsDir)
        clearDirectoryContents(stagedAssetsDir)
        clearDirectoryContents(updatesDir)
        val activeName = activeApkPath?.let { File(it).name }
        val keep = if (activeName != null) setOf(activeName) else emptySet()
        clearDirectoryContents(importsDir, keepFilenames = keep)
    }

    suspend fun importImageAssetFromUri(uri: Uri, paramKey: String): Result<ImportedSafFile> =
        withContext(Dispatchers.IO) {
            runCatching {
                val maxAssetBytes = 10L * 1024L * 1024L
                val resolver = context.contentResolver
                val displayName = queryDisplayName(resolver, uri) ?: "${sanitizeFileName(paramKey)}.png"
                val safeKey = sanitizeFileName(paramKey)
                val targetName = "${System.currentTimeMillis()}_${safeKey}_${sanitizeFileName(displayName)}"
                val destFile = File(stagedAssetsDir, targetName)

                resolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var total = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count <= 0) break
                            total += count
                            require(total <= maxAssetBytes) { "Image asset exceeds 10 MB limit." }
                            output.write(buffer, 0, count)
                        }
                        output.flush()
                    }
                } ?: error("Unable to read selected image asset.")

                if (!destFile.exists() || destFile.length() == 0L) {
                    destFile.delete()
                    error("Selected image file is empty.")
                }

                ImportedSafFile(
                    file = destFile,
                    originalDisplayName = displayName,
                    sizeBytes = destFile.length()
                )
            }
        }

    fun clearRecipeCache() {
        clearDirectoryContents(recipesDir)
    }

    private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? {
        return runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()
    }

    companion object {
        fun sanitizeFileName(raw: String): String {
            val base = raw
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .replace("..", "")
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .trim('_')
                .take(80)
            return base.ifBlank { "artifact" }
        }

        fun sanitizeApkFileName(raw: String): String {
            val cleaned = sanitizeFileName(raw)
            return if (cleaned.endsWith(".apk", ignoreCase = true)) cleaned else "$cleaned.apk"
        }
    }
}

package com.apkmodifier.app.engine.impl

import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.zip.ZipFile

data class ArchiveInspectionSummary(
    val isValidZip: Boolean,
    val hasAndroidManifest: Boolean,
    val hasResourcesArsc: Boolean,
    val dexCount: Int,
    val archiveEntryCount: Int,
    val nativeAbis: List<String>,
    val hasMetaInfSignatureFiles: Boolean,
    val hasApkSigBlockV2OrV3: Boolean,
    val fileSha256: String?,
    val errorMessage: String? = null
)

object ApkArchiveInspector {

    private val APK_SIG_BLOCK_MAGIC = "APK Sig Block 42".toByteArray(Charsets.US_ASCII)

    fun inspect(apkFile: File): ArchiveInspectionSummary {
        if (!apkFile.exists() || !apkFile.isFile) {
            return ArchiveInspectionSummary(
                isValidZip = false,
                hasAndroidManifest = false,
                hasResourcesArsc = false,
                dexCount = 0,
                archiveEntryCount = 0,
                nativeAbis = emptyList(),
                hasMetaInfSignatureFiles = false,
                hasApkSigBlockV2OrV3 = false,
                fileSha256 = null,
                errorMessage = "APK file does not exist or is not readable."
            )
        }

        val sha256 = computeSha256(apkFile)

        return try {
            var hasManifest = false
            var hasResources = false
            var dexCount = 0
            var entryCount = 0
            var hasMetaInfSig = false
            val abis = linkedSetOf<String>()

            ZipFile(apkFile).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    entryCount++
                    val name = entry.name
                    when {
                        name == "AndroidManifest.xml" -> hasManifest = true
                        name == "resources.arsc" -> hasResources = true
                        name.startsWith("classes") && name.endsWith(".dex") -> dexCount++
                        name.startsWith("lib/") -> {
                            val parts = name.split('/')
                            if (parts.size >= 3 && parts[1].isNotBlank()) {
                                abis += parts[1]
                            }
                        }
                        name.startsWith("META-INF/") &&
                            (name.endsWith(".RSA") || name.endsWith(".DSA") || name.endsWith(".EC") || name.endsWith(".SF")) -> {
                            hasMetaInfSig = true
                        }
                    }
                }
            }

            val hasSigBlock = detectApkSigBlockMagic(apkFile)

            ArchiveInspectionSummary(
                isValidZip = true,
                hasAndroidManifest = hasManifest,
                hasResourcesArsc = hasResources,
                dexCount = dexCount,
                archiveEntryCount = entryCount,
                nativeAbis = abis.sorted(),
                hasMetaInfSignatureFiles = hasMetaInfSig,
                hasApkSigBlockV2OrV3 = hasSigBlock,
                fileSha256 = sha256
            )
        } catch (ex: Exception) {
            ArchiveInspectionSummary(
                isValidZip = false,
                hasAndroidManifest = false,
                hasResourcesArsc = false,
                dexCount = 0,
                archiveEntryCount = 0,
                nativeAbis = emptyList(),
                hasMetaInfSignatureFiles = false,
                hasApkSigBlockV2OrV3 = false,
                fileSha256 = sha256,
                errorMessage = ex.message ?: "Failed to read APK zip archive."
            )
        }
    }

    fun computeSha256(file: File): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    fun sha256Bytes(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(bytes).joinToString("") { "%02x".format(it) }
    }

    /**
     * Scans near the ZIP End of Central Directory / Central Directory boundary
     * for the canonical "APK Sig Block 42" magic marker used by v2/v3/v3.1 schemes.
     */
    private fun detectApkSigBlockMagic(apkFile: File): Boolean = runCatching {
        val length = apkFile.length()
        if (length < 64L) return@runCatching false
        // Check tail up to 2MB where EOCD + Central Directory + SigBlock live for standard APKs,
        // or check using RandomAccessFile reading the EOCD central directory offset directly.
        java.io.RandomAccessFile(apkFile, "r").use { raf ->
            val maxSearch = minOf(length, 65_557L).toInt()
            val tailStart = length - maxSearch
            val tail = ByteArray(maxSearch)
            raf.seek(tailStart)
            raf.readFully(tail)

            var eocdOffsetInTail = -1
            for (i in maxSearch - 22 downTo 0) {
                if (tail[i] == 0x50.toByte() &&
                    tail[i + 1] == 0x4B.toByte() &&
                    tail[i + 2] == 0x05.toByte() &&
                    tail[i + 3] == 0x06.toByte()
                ) {
                    eocdOffsetInTail = i
                    break
                }
            }
            if (eocdOffsetInTail < 0) return@runCatching false

            val cdOffset = java.nio.ByteBuffer.wrap(tail, eocdOffsetInTail + 16, 4)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN)
                .int.toLong() and 0xFFFFFFFFL

            if (cdOffset < 24L || cdOffset > length) return@runCatching false
            val magicPos = cdOffset - 16L
            val magicBytes = ByteArray(16)
            raf.seek(magicPos)
            raf.readFully(magicBytes)
            magicBytes.contentEquals(APK_SIG_BLOCK_MAGIC)
        }
    }.getOrDefault(false)
}

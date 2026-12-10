package com.apkmodifier.app.engine.impl.patcher

import com.reandroid.apk.ApkModule
import com.reandroid.archive.ByteInputSource
import com.reandroid.arsc.chunk.PackageBlock
import com.reandroid.arsc.chunk.TableBlock
import com.reandroid.arsc.value.ValueType
import com.reandroid.graphics.AndroidColor
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.util.zip.CRC32
import java.util.zip.Deflater

/**
 * Operates directly on compiled `resources.arsc` (`TableBlock`) and binary/drawable APK entries
 * without requiring full APKTool source decompilation.
 */
object BinaryResourceEditor {

    fun requireOrInitTableBlock(apkModule: ApkModule): TableBlock {
        apkModule.ensureTableBlock()
        val table = apkModule.tableBlock ?: error("Unable to open or initialize resources.arsc")
        table.setNull(false)
        if (table.isEmpty) {
            val pkgName = apkModule.packageName?.takeIf { it.isNotBlank() } ?: "com.apkmodifier.target"
            table.newPackage(0x7f, pkgName)
        }
        BinaryXmlEditor.ensureFramework(apkModule)
        return table
    }

    fun pickMainPackage(tableBlock: TableBlock, preferredPkgName: String? = null): PackageBlock {
        if (!preferredPkgName.isNullOrBlank()) {
            val matched = tableBlock.listPackages().firstOrNull { it.name == preferredPkgName }
            if (matched != null) return matched
        }
        return tableBlock.currentPackage
            ?: tableBlock.listPackages().firstOrNull { it.id == 0x7f }
            ?: tableBlock.pickOrEmptyPackage()
    }

    fun parseColorArgbInt(rawHex: String): Int {
        val cleaned = rawHex.trim().removePrefix("#")
        val normalized = when (cleaned.length) {
            6 -> "FF$cleaned"
            8 -> cleaned
            3 -> "FF${cleaned[0]}${cleaned[0]}${cleaned[1]}${cleaned[1]}${cleaned[2]}${cleaned[2]}"
            4 -> "${cleaned[0]}${cleaned[0]}${cleaned[1]}${cleaned[1]}${cleaned[2]}${cleaned[2]}${cleaned[3]}${cleaned[3]}"
            else -> throw IllegalArgumentException("Invalid hex color '$rawHex'; expected #AARRGGBB or #RRGGBB.")
        }
        val unsigned = normalized.toLong(16)
        return unsigned.toInt()
    }

    fun formatHexArgb(argb: Int): String = String.format("#%08X", argb)

    fun updateColorResource(
        apkModule: ApkModule,
        resourceKey: String,
        hexColor: String,
        fallbackKeys: List<String> = emptyList(),
        createIfMissing: Boolean = false
    ): String {
        val table = requireOrInitTableBlock(apkModule)
        val pkg = pickMainPackage(table, apkModule.packageName)
        val argb = parseColorArgbInt(hexColor)
        val androidColor = AndroidColor.parseHex(formatHexArgb(argb))

        val keysToTry = listOf(resourceKey) + fallbackKeys
        var updatedCount = 0
        var resolvedKey = resourceKey

        for (candidateKey in keysToTry) {
            val resEntry = pkg.getResource("color", candidateKey) ?: continue
            val it = resEntry.iterator()
            while (it.hasNext()) {
                val entry = it.next()
                if (!entry.isComplex) {
                    entry.setValueAsColor(androidColor)
                    updatedCount++
                }
            }
            if (updatedCount > 0) {
                resolvedKey = candidateKey
                break
            }
        }

        if (updatedCount == 0 && createIfMissing) {
            val created = pkg.getOrCreate("", "color", resourceKey)
            created.setValueAsColor(androidColor)
            updatedCount = 1
            resolvedKey = resourceKey
        }

        if (updatedCount == 0) {
            throw IllegalStateException("Color resource '$resourceKey' was not found in resources.arsc.")
        }

        apkModule.keepTableBlockChanges()
        return "Updated color/$resolvedKey ($updatedCount config entries) -> ${formatHexArgb(argb)}"
    }

    fun updateStringResource(
        apkModule: ApkModule,
        resourceKey: String,
        newValue: String,
        appendSuffixMode: Boolean
    ): String {
        val table = requireOrInitTableBlock(apkModule)
        val pkg = pickMainPackage(table, apkModule.packageName)
        val resEntry = pkg.getResource("string", resourceKey)
            ?: run {
                val available = pkg.resources.asSequence()
                    .map { "${it.type}/${it.name}" }
                    .toList()
                throw IllegalStateException(
                    "String resource '$resourceKey' was not found in resources.arsc (pkg=${pkg.name}, available=$available)."
                )
            }

        var updatedCount = 0
        val it = resEntry.iterator()
        while (it.hasNext()) {
            val entry = it.next()
            if (!entry.isComplex) {
                val finalText = if (appendSuffixMode) {
                    val existing = entry.valueAsString ?: ""
                    if (existing.endsWith(newValue)) existing else "$existing$newValue"
                } else {
                    newValue
                }
                entry.setValueAsString(finalText)
                updatedCount++
            }
        }
        apkModule.keepTableBlockChanges()
        return "Updated string/$resourceKey ($updatedCount entries)"
    }

    fun updateIntegerResource(
        apkModule: ApkModule,
        resourceKey: String,
        intValue: Int
    ): String {
        val table = requireOrInitTableBlock(apkModule)
        val pkg = pickMainPackage(table, apkModule.packageName)
        val entry = pkg.getOrCreate("", "integer", resourceKey)
        entry.setValueAsRaw(ValueType.DEC, intValue)
        apkModule.keepTableBlockChanges()
        return "Set integer/$resourceKey = $intValue"
    }

    /**
     * Ensures resource IDs exist in `resources.arsc` (e.g., `id:exo_rew`, `drawable:am_watermark`).
     * Returns the resource ID (`0x7fxxxxxx`).
     */
    fun ensureResourceEntryId(
        apkModule: ApkModule,
        type: String,
        name: String
    ): Int {
        val table = requireOrInitTableBlock(apkModule)
        val pkg = pickMainPackage(table, apkModule.packageName)
        val existingId = pkg.resolveResourceId(type, name)
        if (existingId != 0) return existingId

        val entry = pkg.getOrCreate("", type, name)
        if (type == "id" && entry.isNull) {
            entry.setValueAsBoolean(false)
        }
        table.refreshFull()
        apkModule.keepTableBlockChanges()
        return entry.resourceId
    }

    /**
     * Packages binary bytes (PNG or compiled XML) into `zipPath` inside APK AND ensures
     * `type/key` points to `zipPath` inside `resources.arsc`.
     */
    fun putFileResource(
        apkModule: ApkModule,
        zipPath: String,
        resourceType: String,
        resourceKey: String,
        bytes: ByteArray,
        overwriteExisting: Boolean = true
    ): Int {
        val table = requireOrInitTableBlock(apkModule)
        val pkg = pickMainPackage(table, apkModule.packageName)

        if (!overwriteExisting && apkModule.containsFile(zipPath)) {
            val id = pkg.resolveResourceId(resourceType, resourceKey)
            if (id != 0) return id
        }

        val qualifiers = extractQualifiersFromResPath(zipPath)
        val entry = pkg.getOrCreate(qualifiers, resourceType, resourceKey)
        entry.setValueAsString(zipPath)

        if (apkModule.containsFile(zipPath)) {
            apkModule.removeInputSource(zipPath)
        }
        val source = ByteInputSource(bytes, zipPath)
        if (zipPath.endsWith(".png", ignoreCase = true) || zipPath.endsWith(".webp", ignoreCase = true)) {
            source.isUncompressed = true
            apkModule.uncompressedFiles.addPath(zipPath)
        }
        apkModule.zipEntryMap.add(source)
        table.refreshFull()
        apkModule.keepTableBlockChanges()
        return entry.resourceId
    }

    fun obfuscateResourceNames(
        apkModule: ApkModule,
        prefix: String
    ): String {
        val table = requireOrInitTableBlock(apkModule)
        val safePrefix = prefix.replace(Regex("[^a-zA-Z0-9_]"), "_").ifBlank { "am_" }
        var renamedCount = 0

        for (pkg in table.listPackages()) {
            val resources = pkg.resources
            while (resources.hasNext()) {
                val res = resources.next()
                // Preserve `attr` / `styleable` contract keys where needed only minimally?
                // Even `id`, `drawable`, `layout`, `string`, `color` obfuscate safely without file renaming!
                val obfuscatedName = "${safePrefix}${res.type.take(2)}_${res.idAndHexSuffix()}"
                res.name = obfuscatedName
                renamedCount++
            }
        }
        table.refreshFull()
        apkModule.keepTableBlockChanges()
        return "Obfuscated $renamedCount SpecString resource identifiers (file paths preserved)"
    }

    private fun com.reandroid.arsc.model.ResourceEntry.idAndHexSuffix(): String {
        return java.lang.Long.toHexString(this.resourceId.toLong() and 0xFFFFFFFFL)
    }

    private fun extractQualifiersFromResPath(zipPath: String): String {
        val segments = zipPath.split('/')
        if (segments.size < 3) return ""
        val typeDir = segments[1]
        val dashIdx = typeDir.indexOf('-')
        return if (dashIdx >= 0 && dashIdx < typeDir.length - 1) {
            typeDir.substring(dashIdx)
        } else {
            ""
        }
    }

    /**
     * Resolves an image asset payload: reads user PNG/WebP file bytes if provided, or generates
     * clean built-in crisp PNG icons/badges when built-in icon keys or fallback badge are requested.
     */
    fun resolveDrawableBytes(
        payloadSpecifier: String,
        userAssetFile: File?
    ): ByteArray {
        if (userAssetFile != null && userAssetFile.exists() && userAssetFile.length() > 0L) {
            val bytes = userAssetFile.readBytes()
            require(isSupportedImageHeader(bytes)) {
                "Selected image file must be a valid PNG, JPEG, or WebP asset."
            }
            return bytes
        }

        return when (payloadSpecifier.trim()) {
            "BUILTIN_REPLAY_10_ICON" -> generateSeekArrowPng(forward = false)
            "BUILTIN_FORWARD_10_ICON" -> generateSeekArrowPng(forward = true)
            else -> generateWorkbenchWatermarkPng()
        }
    }

    private fun isSupportedImageHeader(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val isPng = bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        val isJpeg = bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()
        val isWebp = bytes[0] == 0x52.toByte() && bytes[1] == 0x49.toByte() &&
            bytes[2] == 0x46.toByte() && bytes[3] == 0x46.toByte() &&
            bytes[8] == 0x57.toByte() && bytes[9] == 0x45.toByte()
        return isPng || isJpeg || isWebp
    }

    /**
     * Generates a valid 48x48 RGBA PNG with crisp cyan/white skip arc + arrow glyph purely in JVM code.
     */
    fun generateSeekArrowPng(forward: Boolean): ByteArray {
        val w = 48
        val h = 48
        val pixels = IntArray(w * h)
        val cx = 23.5
        val cy = 23.5
        for (y in 0 until h) {
            for (x in 0 until w) {
                val dx = x - cx
                val dy = y - cy
                val r = kotlin.math.hypot(dx, dy)
                val onRing = r in 13.5..17.2 && dy >= -14.0
                val notchGap = if (forward) (dx > 4 && dy < -9) else (dx < -4 && dy < -9)
                val arrowHead = if (forward) {
                    (x in 27..35) && kotlin.math.abs(y - 10) <= (35 - x) / 2
                } else {
                    (x in 12..20) && kotlin.math.abs(y - 10) <= (x - 12) / 2
                }
                val isCenterDot = r <= 4.0
                if ((onRing && !notchGap) || arrowHead || isCenterDot) {
                    pixels[y * w + x] = 0xFFFFFFFF.toInt()
                }
            }
        }
        return encodeRgbaPng(w, h, pixels)
    }

    /**
     * Generates a clean 72x50 rounded badge RGBA PNG as built-in watermark fallback.
     */
    fun generateWorkbenchWatermarkPng(): ByteArray {
        val w = 72
        val h = 50
        val pixels = IntArray(w * h)
        for (y in 4 until h - 4) {
            for (x in 4 until w - 4) {
                val border = x < 7 || x >= w - 7 || y < 7 || y >= h - 7
                pixels[y * w + x] = if (border) {
                    0xE638BDF8.toInt() // Cyan border (#38BDF8)
                } else {
                    0xB00F172A.toInt() // Translucent obsidian fill
                }
            }
        }
        return encodeRgbaPng(w, h, pixels)
    }

    fun encodeRgbaPng(width: Int, height: Int, argbPixels: IntArray): ByteArray {
        require(argbPixels.size == width * height)
        val raw = ByteArrayOutputStream(height * (1 + width * 4))
        for (y in 0 until height) {
            raw.write(0) // filter type None
            for (x in 0 until width) {
                val argb = argbPixels[y * width + x]
                raw.write((argb ushr 16) and 0xFF) // R
                raw.write((argb ushr 8) and 0xFF)  // G
                raw.write(argb and 0xFF)          // B
                raw.write((argb ushr 24) and 0xFF) // A
            }
        }

        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        deflater.setInput(raw.toByteArray())
        deflater.finish()
        val idatOut = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (!deflater.finished()) {
            val count = deflater.deflate(buf)
            idatOut.write(buf, 0, count)
        }
        deflater.end()

        val png = ByteArrayOutputStream()
        png.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))

        val ihdr = ByteArrayOutputStream()
        DataOutputStream(ihdr).use { dos ->
            dos.writeInt(width)
            dos.writeInt(height)
            dos.writeByte(8) // bit depth
            dos.writeByte(6) // color type RGBA
            dos.writeByte(0)
            dos.writeByte(0)
            dos.writeByte(0)
        }
        writePngChunk(png, "IHDR", ihdr.toByteArray())
        writePngChunk(png, "IDAT", idatOut.toByteArray())
        writePngChunk(png, "IEND", ByteArray(0))
        return png.toByteArray()
    }

    private fun writePngChunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        val dos = DataOutputStream(out)
        dos.writeInt(data.size)
        dos.write(typeBytes)
        dos.write(data)
        val crc = CRC32()
        crc.update(typeBytes)
        crc.update(data)
        dos.writeInt(crc.value.toInt())
    }
}

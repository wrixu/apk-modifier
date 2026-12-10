package com.apkmodifier.app.engine.impl.patcher

import com.apkmodifier.app.engine.model.ManifestComponentType
import com.reandroid.apk.AndroidFrameworks
import com.reandroid.apk.ApkModule
import com.reandroid.archive.ByteInputSource
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock
import com.reandroid.arsc.chunk.xml.ResXmlDocument
import com.reandroid.arsc.chunk.xml.ResXmlElement
import com.reandroid.arsc.value.ValueType
import com.reandroid.xml.XMLFactory
import org.xmlpull.v1.XmlPullParser

/**
 * Manipulates compiled binary Android XML (`AndroidManifest.xml` and `res/**/*.xml`)
 * directly using `ARSCLib` with bundled Android framework resource IDs.
 */
object BinaryXmlEditor {

    private const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"
    private const val ANDROID_PREFIX = "android"

    private val SCREEN_ORIENTATION_ENUMS = mapOf(
        "unspecified" to -1,
        "landscape" to 0,
        "portrait" to 1,
        "user" to 2,
        "behind" to 3,
        "sensor" to 4,
        "nosensor" to 5,
        "sensorlandscape" to 6,
        "sensorportrait" to 7,
        "reverselandscape" to 8,
        "reverseportrait" to 9,
        "fullsensor" to 10,
        "userlandscape" to 11,
        "userportrait" to 12,
        "fulluser" to 13,
        "locked" to 14
    )

    fun ensureFramework(apkModule: ApkModule) {
        val manifest = apkModule.androidManifest
        val targetSdk = runCatching { manifest?.targetSdkVersion }.getOrNull() ?: 35
        val fw = AndroidFrameworks.getBestMatch(targetSdk) ?: AndroidFrameworks.getLatest()
        if (fw != null) {
            AndroidFrameworks.setCurrent(fw)
            val table = apkModule.getTableBlock(false)
            if (table != null) {
                if (!table.hasFramework()) {
                    table.addFramework(fw.tableBlock)
                }
                if (manifest != null && manifest.packageBlock == null) {
                    manifest.packageBlock = BinaryResourceEditor.pickMainPackage(table, apkModule.packageName)
                }
            }
        }
        apkModule.setLoadDefaultFramework(true)
    }

    private fun resolveAndroidFrameworkAttrId(attrName: String): Int {
        val fw = AndroidFrameworks.getCurrent() ?: AndroidFrameworks.getLatest()
        val fromFw = fw?.tableBlock?.getAttrResource("android", attrName)?.resourceId
            ?: fw?.tableBlock?.pickOne()?.getAttrResource(attrName)?.resourceId
            ?: 0
        if (fromFw != 0) return fromFw
        return when (attrName) {
            "name" -> 0x01010003
            "id" -> 0x010100d0
            "background" -> 0x010100d4
            "visibility" -> 0x010100dc
            "layout_width" -> 0x010100f4
            "layout_height" -> 0x010100f5
            "src" -> 0x01010119
            "authorities" -> 0x01010018
            "exported" -> 0x01010010
            "screenOrientation" -> 0x0101001e
            "initOrder" -> 0x010102c2
            "translationX" -> 0x0101032a
            "supportsRtl" -> 0x010103af
            "layout_marginStart" -> 0x010103b5
            "layoutDirection" -> 0x010103b0
            "usesCleartextTraffic" -> 0x010104ec
            "networkSecurityConfig" -> 0x01010527
            else -> 0
        }
    }

    fun editManifestAttribute(
        apkModule: ApkModule,
        elementTag: String,
        attribute: String,
        rawValue: String
    ): String {
        ensureFramework(apkModule)
        val manifest = apkModule.androidManifest
            ?: throw IllegalStateException("APK does not contain a parseable AndroidManifest.xml.")

        val attrName = attribute.substringAfter(':')
        val isAndroidNs = attribute.startsWith("android:")
        val elements = resolveManifestTargetElements(manifest, elementTag)
        if (elements.isEmpty()) {
            throw IllegalStateException("Manifest target '$elementTag' was not found in AndroidManifest.xml.")
        }

        var updated = 0
        for (el in elements) {
            setElementAttribute(
                document = manifest,
                element = el,
                isAndroidNs = isAndroidNs,
                attrName = attrName,
                value = rawValue,
                apkModule = apkModule
            )
            updated++
        }

        manifest.refreshFull()
        apkModule.keepManifestChanges()
        return "Updated AndroidManifest.xml <$elementTag> ($updated node(s)) $attribute=\"$rawValue\""
    }

    fun addManifestComponent(
        apkModule: ApkModule,
        componentType: ManifestComponentType,
        componentName: String,
        authorities: String?,
        exported: Boolean,
        initOrder: Int?
    ): String {
        ensureFramework(apkModule)
        val manifest = apkModule.androidManifest
            ?: throw IllegalStateException("APK does not contain AndroidManifest.xml.")
        val pkgName = manifest.packageName?.takeIf { it.isNotBlank() }
            ?: "com.apkmodifier.target"

        val resolvedName = componentName.replace("{{PACKAGE_NAME}}", pkgName)
        val resolvedAuthorities = authorities?.replace("{{PACKAGE_NAME}}", pkgName)

        when (componentType) {
            ManifestComponentType.USES_PERMISSION -> {
                if (manifest.getUsesPermission(resolvedName) == null) {
                    manifest.addUsesPermission(resolvedName)
                }
                manifest.refreshFull()
                apkModule.keepManifestChanges()
                return "Ensured <uses-permission android:name=\"$resolvedName\" />"
            }

            ManifestComponentType.PROVIDER -> {
                val appElement = manifest.orCreateApplicationElement
                val existing = appElement.listElements("provider").firstOrNull { providerEl ->
                    val existingName = AndroidManifestBlock.getAndroidNameValue(providerEl)
                    existingName == resolvedName ||
                        (resolvedAuthorities != null &&
                            providerEl.searchAttributeByName("authorities")?.valueAsString == resolvedAuthorities)
                }

                val providerEl = existing ?: appElement.newElement("provider")
                setElementAttribute(manifest, providerEl, true, "name", resolvedName, apkModule)
                if (!resolvedAuthorities.isNullOrBlank()) {
                    setElementAttribute(manifest, providerEl, true, "authorities", resolvedAuthorities, apkModule)
                }
                setElementAttribute(manifest, providerEl, true, "exported", exported.toString(), apkModule)
                if (initOrder != null) {
                    setElementAttribute(manifest, providerEl, true, "initOrder", initOrder.toString(), apkModule)
                }

                manifest.refreshFull()
                apkModule.keepManifestChanges()
                return "Registered <provider android:name=\"$resolvedName\" authorities=\"$resolvedAuthorities\" />"
            }

            ManifestComponentType.QUERIES_PACKAGE -> {
                val manifestEl = manifest.manifestElement ?: manifest.documentElement
                    ?: throw IllegalStateException("AndroidManifest.xml missing root <manifest> element.")
                val queriesEl = manifestEl.listElements("queries").firstOrNull()
                    ?: manifestEl.newElement("queries")
                val alreadyExists = queriesEl.listElements("package").any { pkgEl ->
                    AndroidManifestBlock.getAndroidNameValue(pkgEl) == resolvedName ||
                        pkgEl.searchAttributeByName("name")?.valueAsString == resolvedName
                }
                if (!alreadyExists) {
                    val pkgEl = queriesEl.newElement("package")
                    setElementAttribute(manifest, pkgEl, true, "name", resolvedName, apkModule)
                }
                manifest.refreshFull()
                apkModule.keepManifestChanges()
                return "Ensured <queries><package android:name=\"$resolvedName\" /></queries>"
            }
        }
    }

    fun writeCompiledXmlResource(
        apkModule: ApkModule,
        zipPath: String,
        resourceType: String,
        resourceKey: String,
        xmlContent: String
    ): String {
        ensureFramework(apkModule)
        val table = BinaryResourceEditor.requireOrInitTableBlock(apkModule)
        val pkg = BinaryResourceEditor.pickMainPackage(table, apkModule.packageName)

        // Pre-allocate any @+id/name or @id/name entries in resources.arsc before XML parser resolves them
        val declaredIds = Regex("android:id\\s*=\\s*[\"']@\\+?id/([a-zA-Z0-9_]+)[\"']")
            .findAll(xmlContent)
            .map { it.groupValues[1] }
            .distinct()
            .toList()
        declaredIds.forEach { idName ->
            BinaryResourceEditor.ensureResourceEntryId(apkModule, "id", idName)
        }

        val doc = ResXmlDocument()
        doc.packageBlock = pkg
        val parser = XMLFactory.newPullParser(xmlContent)
        doc.parse(parser)
        doc.fixNamespaces()
        doc.autoSetAttributeNames()

        // Ensure android:id=@+id/... attributes encode strictly as ValueType.REFERENCE pointing to resources.arsc
        val root = doc.documentElement
        if (root != null) {
            val iter = root.recursiveElements()
            while (iter.hasNext()) {
                val el = iter.next()
                val idAttr = el.searchAttributeByName("id") ?: continue
                if (idAttr.valueType != ValueType.REFERENCE || idAttr.data == 0) {
                    val rawStr = idAttr.valueAsString
                    val idName = rawStr?.substringAfterLast('/')?.trim()
                    if (!idName.isNullOrBlank()) {
                        val resId = pkg.resolveResourceId("id", idName).takeIf { it != 0 }
                            ?: BinaryResourceEditor.ensureResourceEntryId(apkModule, "id", idName)
                        setElementAttribute(doc, el, true, "id", "@id/$idName", apkModule)
                        if (idAttr.valueType != ValueType.REFERENCE || idAttr.data == 0) {
                            idAttr.setValueAsResourceId(resId)
                        }
                    }
                }
            }
        }

        doc.refreshFull()

        val binaryXmlBytes = doc.bytes
        val id = BinaryResourceEditor.putFileResource(
            apkModule = apkModule,
            zipPath = zipPath,
            resourceType = resourceType,
            resourceKey = resourceKey,
            bytes = binaryXmlBytes,
            overwriteExisting = true
        )
        return "Compiled binary XML '$zipPath' (0x${Integer.toHexString(id)})"
    }

    fun editBinaryXmlAttribute(
        apkModule: ApkModule,
        targetPath: String,
        nodePath: String,
        attribute: String,
        newValue: String
    ): String {
        ensureFramework(apkModule)
        if (!apkModule.containsFile(targetPath)) {
            throw IllegalStateException("Target binary XML '$targetPath' was not found in APK archive.")
        }

        val doc = apkModule.loadResXmlDocument(targetPath)
        val pkg = BinaryResourceEditor.pickMainPackage(
            BinaryResourceEditor.requireOrInitTableBlock(apkModule),
            apkModule.packageName
        )
        doc.packageBlock = pkg

        val root = doc.documentElement
            ?: throw IllegalStateException("XML document '$targetPath' has no root element.")

        val targetElements = resolveXmlElements(root, nodePath)
        if (targetElements.isEmpty()) {
            throw IllegalStateException("No matching XML element for nodePath '$nodePath' in '$targetPath'.")
        }

        val isAndroidNs = attribute.startsWith("android:")
        val cleanAttrName = attribute.substringAfter(':')

        targetElements.forEach { el ->
            setElementAttribute(doc, el, isAndroidNs, cleanAttrName, newValue, apkModule)
        }
        doc.refreshFull()

        replaceBinaryXmlEntry(apkModule, targetPath, doc.bytes)
        return "Updated '$targetPath' (${targetElements.size} node(s)) $attribute=\"$newValue\""
    }

    fun insertIntoBinaryLayoutXml(
        apkModule: ApkModule,
        targetPath: String,
        parentPath: String,
        afterId: String?,
        xmlSnippet: String,
        ensureResourceIds: List<String>
    ): String {
        ensureFramework(apkModule)
        val table = BinaryResourceEditor.requireOrInitTableBlock(apkModule)
        val pkg = BinaryResourceEditor.pickMainPackage(table, apkModule.packageName)

        // Ensure referenced resource IDs exist in resources.arsc before compiling XML attributes
        ensureResourceIds.forEach { spec ->
            val parts = spec.split(':', limit = 2)
            if (parts.size == 2) {
                BinaryResourceEditor.ensureResourceEntryId(apkModule, parts[0].trim(), parts[1].trim())
            }
        }

        if (!apkModule.containsFile(targetPath)) {
            throw IllegalStateException("Target layout XML '$targetPath' was not found in APK archive.")
        }

        val doc = apkModule.loadResXmlDocument(targetPath)
        doc.packageBlock = pkg
        val root = doc.documentElement
            ?: throw IllegalStateException("Layout '$targetPath' has no root element.")

        val elementsToInsert = parseSnippetElements(xmlSnippet)
        if (elementsToInsert.isEmpty()) {
            throw IllegalStateException("XML snippet produced no elements to insert.")
        }

        var parentElement: ResXmlElement? = null
        var insertIndex = -1

        if (!afterId.isNullOrBlank()) {
            val anchor = findElementByAndroidId(root, afterId)
            if (anchor != null && anchor.parentElement != null) {
                parentElement = anchor.parentElement
                insertIndex = findChildElementIndex(parentElement, anchor) + 1
            }
        }

        if (parentElement == null) {
            parentElement = resolveXmlElements(root, parentPath).firstOrNull() ?: root
            insertIndex = parentElement.elementsCount
        }

        val existingIds = collectAllAndroidIds(root)
        var insertedCount = 0

        for (spec in elementsToInsert) {
            val candidateId = spec.attributes["android:id"]
                ?.substringAfter("@id/")
                ?.substringAfter("@+id/")
            if (candidateId != null && candidateId in existingIds) {
                // Skip duplicate ID injection cleanly while still reporting idempotent success
                continue
            }

            val insertedEl = if (insertIndex in 0..parentElement.elementsCount) {
                parentElement.newElementAt(insertIndex, spec.tagName)
            } else {
                parentElement.newElement(spec.tagName)
            }
            insertIndex++
            insertedCount++

            spec.attributes.forEach { (rawKey, rawVal) ->
                val isAndroid = rawKey.startsWith("android:")
                val attrName = rawKey.substringAfter(':')

                // Gracefully skip optional style references if style entry isn't defined in target APK
                if (attrName == "style" && rawVal.startsWith("@style/")) {
                    val styleKey = rawVal.removePrefix("@style/")
                    val resolved = pkg.resolveResourceId("style", styleKey)
                    if (resolved == 0) return@forEach
                }

                setElementAttribute(doc, insertedEl, isAndroid, attrName, rawVal, apkModule)
            }
        }

        doc.fixNamespaces()
        doc.autoSetAttributeNames()
        doc.refreshFull()
        replaceBinaryXmlEntry(apkModule, targetPath, doc.bytes)

        return "Inserted $insertedCount element(s) into '$targetPath' (${if (insertedCount == 0) "already present" else "new controls added"})"
    }

    private fun replaceBinaryXmlEntry(apkModule: ApkModule, targetPath: String, bytes: ByteArray) {
        val existingSource = apkModule.getInputSource(targetPath)
        val wasUncompressed = existingSource?.isUncompressed ?: false
        apkModule.removeInputSource(targetPath)
        val replacement = ByteInputSource(bytes, targetPath)
        if (wasUncompressed) {
            replacement.isUncompressed = true
        }
        apkModule.zipEntryMap.add(replacement)
    }

    private fun resolveManifestTargetElements(
        manifest: AndroidManifestBlock,
        elementTag: String
    ): List<ResXmlElement> {
        val root = manifest.documentElement ?: return emptyList()
        if (elementTag == "manifest") return listOf(root)
        if (elementTag == "application") return listOfNotNull(manifest.applicationElement)

        val nameMatch = Regex("^activity\\[@name=['\"]([^'\"]+)['\"]\\]$").find(elementTag)
        if (nameMatch != null) {
            val pattern = nameMatch.groupValues[1]
            val activities = manifest.listActivities()
            val directMatches = activities.filter { el ->
                val raw = AndroidManifestBlock.getAndroidNameValue(el).orEmpty()
                raw == pattern ||
                    raw.endsWith(".$pattern") ||
                    raw.contains(pattern, ignoreCase = true)
            }
            if (directMatches.isNotEmpty()) return directMatches

            // Fallback: match any video player activity if AppCreator uses custom naming
            if (pattern.contains("player", ignoreCase = true)) {
                val playerFallback = activities.filter { el ->
                    AndroidManifestBlock.getAndroidNameValue(el).orEmpty()
                        .contains("player", ignoreCase = true)
                }
                if (playerFallback.isNotEmpty()) return playerFallback
            }
            return emptyList()
        }

        return manifest.applicationElement?.listElements(elementTag).orEmpty()
    }

    private fun resolveXmlElements(root: ResXmlElement, nodePath: String): List<ResXmlElement> {
        val trimmed = nodePath.trim().trimStart('/')
        if (trimmed.isBlank() || trimmed == "root" || trimmed == root.name) {
            return listOf(root)
        }
        val tagName = trimmed.substringAfterLast('/').substringBefore('[')
        if (root.name.equals(tagName, ignoreCase = true)) {
            return listOf(root)
        }
        val matches = mutableListOf<ResXmlElement>()
        val it = root.recursiveElements { el -> el.name.equals(tagName, ignoreCase = true) }
        while (it.hasNext()) {
            matches += it.next()
        }
        return matches
    }

    private fun findElementByAndroidId(root: ResXmlElement, targetIdName: String): ResXmlElement? {
        val it = root.recursiveElements()
        while (it.hasNext()) {
            val el = it.next()
            val idAttr = el.idAttribute ?: el.searchAttributeByName("id") ?: continue
            val decoded = runCatching { idAttr.decodeValue(false) }.getOrNull()
                ?: idAttr.valueAsString
                ?: continue
            val shortName = decoded.substringAfterLast('/')
            if (shortName == targetIdName) {
                return el
            }
            val pkg = el.parentDocument?.packageBlock
            if (pkg != null && idAttr.valueType == ValueType.REFERENCE) {
                val resolvedId = pkg.resolveResourceId("id", targetIdName)
                if (resolvedId != 0 && idAttr.data == resolvedId) {
                    return el
                }
            }
        }
        return null
    }

    private fun collectAllAndroidIds(root: ResXmlElement): Set<String> {
        val result = linkedSetOf<String>()
        val it = root.recursiveElements()
        while (it.hasNext()) {
            val el = it.next()
            val idAttr = el.idAttribute ?: el.searchAttributeByName("id") ?: continue
            val decoded = runCatching { idAttr.decodeValue(false) }.getOrNull()
                ?: idAttr.valueAsString
            if (!decoded.isNullOrBlank()) {
                result += decoded.substringAfterLast('/')
            }
            val pkg = el.parentDocument?.packageBlock
            if (pkg != null && idAttr.valueType == ValueType.REFERENCE) {
                val entry = pkg.tableBlock?.getResource(idAttr.data)
                if (entry != null && entry.type == "id" && !entry.name.isNullOrBlank()) {
                    result += entry.name
                }
            }
        }
        return result
    }

    private fun findChildElementIndex(parent: ResXmlElement, target: ResXmlElement): Int {
        val it = parent.elements
        var idx = 0
        while (it.hasNext()) {
            val child = it.next()
            if (child === target) return idx
            idx++
        }
        return parent.elementsCount - 1
    }

    private fun setElementAttribute(
        document: ResXmlDocument,
        element: ResXmlElement,
        isAndroidNs: Boolean,
        attrName: String,
        value: String,
        apkModule: ApkModule
    ) {
        val root = document.documentElement ?: element.rootElement
        if (isAndroidNs && root != null) {
            root.getOrCreateNamespace(ANDROID_NAMESPACE, ANDROID_PREFIX)
        }

        val attr = if (isAndroidNs) {
            val frameworkAttrId = resolveAndroidFrameworkAttrId(attrName)
            if (frameworkAttrId != 0) {
                element.getOrCreateAndroidAttribute(attrName, frameworkAttrId)
            } else {
                element.searchAttributeByName(attrName)
                    ?: element.newAttribute().also { created -> created.name = attrName }
            }
        } else {
            element.searchAttributeByName(attrName) ?: element.newAttribute().also { created ->
                created.name = attrName
            }
        }

        val uri = if (isAndroidNs) ANDROID_NAMESPACE else null
        val prefix = if (isAndroidNs) ANDROID_PREFIX else null

        fun applyNameAndNamespace() {
            if (isAndroidNs) {
                val frameworkAttrId = resolveAndroidFrameworkAttrId(attrName)
                if (frameworkAttrId != 0) {
                    attr.setName(attrName, frameworkAttrId)
                    attr.setNamespace(uri, prefix)
                } else {
                    attr.encodeAttributeName(uri, prefix, attrName)
                }
            } else {
                attr.encodeAttributeName(uri, prefix, attrName)
            }
        }

        // Handle enum/color/bool/reference fallbacks cleanly before invoking full StyleValue coder
        if (attrName == "screenOrientation") {
            val enumVal = SCREEN_ORIENTATION_ENUMS[value.lowercase()]
            if (enumVal != null) {
                applyNameAndNamespace()
                attr.setTypeAndData(ValueType.DEC, enumVal)
                return
            }
        }

        if (value == "@null") {
            applyNameAndNamespace()
            attr.setTypeAndData(ValueType.NULL, 0)
            return
        }

        if (value.startsWith("@xml/") || value.startsWith("@drawable/") || value.startsWith("@id/") || value.startsWith("@+id/")) {
            val cleanRef = value.removePrefix("@+")
            val refType = cleanRef.removePrefix("@").substringBefore('/')
            val refName = cleanRef.substringAfter('/')
            val table = BinaryResourceEditor.requireOrInitTableBlock(apkModule)
            val pkg = BinaryResourceEditor.pickMainPackage(table, apkModule.packageName)
            val resId = pkg.resolveResourceId(refType, refName).takeIf { it != 0 }
                ?: BinaryResourceEditor.ensureResourceEntryId(apkModule, refType, refName)
            applyNameAndNamespace()
            attr.setValueAsResourceId(resId)
            return
        }

        if (value.startsWith("#")) {
            val argb = BinaryResourceEditor.parseColorArgbInt(value)
            applyNameAndNamespace()
            attr.setTypeAndData(ValueType.COLOR_ARGB8, argb)
            return
        }

        if (value.equals("true", ignoreCase = true) || value.equals("false", ignoreCase = true)) {
            if (isBooleanManifestOrXmlAttr(attrName)) {
                applyNameAndNamespace()
                attr.setValueAsBoolean(value.equals("true", ignoreCase = true))
                return
            }
        }

        val encodedOk = runCatching {
            attr.encode(false, uri, prefix, attrName, value)
        }.isSuccess

        if (!encodedOk || (isAndroidNs && attr.nameId == 0)) {
            applyNameAndNamespace()
            val asInt = value.toIntOrNull()
            if (asInt != null && attrName == "initOrder") {
                attr.setTypeAndData(ValueType.DEC, asInt)
            } else {
                attr.valueAsString = value
            }
        }
    }

    private fun isBooleanManifestOrXmlAttr(attrName: String): Boolean {
        return attrName in setOf(
            "supportsRtl",
            "usesCleartextTraffic",
            "exported",
            "enabled",
            "debuggable",
            "enforceNavigationBarContrast"
        )
    }

    private data class ParsedElementSpec(
        val tagName: String,
        val attributes: Map<String, String>
    )

    private fun parseSnippetElements(snippet: String): List<ParsedElementSpec> {
        val trimmed = snippet.trimStart()
        val wrapped = if (trimmed.startsWith("<controls") && trimmed.contains("xmlns:android")) {
            trimmed
        } else if (trimmed.startsWith("<controls>")) {
            trimmed.replaceFirst(
                "<controls>",
                "<controls xmlns:android=\"$ANDROID_NAMESPACE\">"
            )
        } else {
            "<controls xmlns:android=\"$ANDROID_NAMESPACE\">$snippet</controls>"
        }
        val parser = XMLFactory.newPullParser(wrapped)
        val list = mutableListOf<ParsedElementSpec>()
        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG) {
                val tag = parser.name
                if (tag != "controls") {
                    val attrs = linkedMapOf<String, String>()
                    for (i in 0 until parser.attributeCount) {
                        val rawName = parser.getAttributeName(i)
                        val attrNamespace = parser.getAttributeNamespace(i)
                        val prefix = parser.getAttributePrefix(i)
                        val fullKey = when {
                            !prefix.isNullOrBlank() -> "$prefix:$rawName"
                            attrNamespace == ANDROID_NAMESPACE -> "android:$rawName"
                            else -> rawName
                        }
                        attrs[fullKey] = parser.getAttributeValue(i)
                    }
                    list += ParsedElementSpec(tagName = tag, attributes = attrs)
                }
            }
            eventType = parser.next()
        }
        return list
    }
}

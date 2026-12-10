package com.apkmodifier.app

import com.android.apksig.ApkVerifier
import com.android.tools.smali.dexlib2.DexFileFactory
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.Opcodes
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.apkmodifier.app.engine.impl.ApkArchiveInspector
import com.apkmodifier.app.engine.impl.patcher.ApkSigningService
import com.apkmodifier.app.engine.impl.patcher.BinaryResourceEditor
import com.apkmodifier.app.engine.impl.patcher.BinaryXmlEditor
import com.apkmodifier.app.engine.impl.patcher.DexPatchEngine
import com.apkmodifier.app.engine.impl.patcher.RealPatchEngine
import com.apkmodifier.app.engine.model.ApkAnalysisResult
import com.apkmodifier.app.engine.model.ApkAnalysisStatus
import com.apkmodifier.app.engine.model.ApkSignatureInfo
import com.apkmodifier.app.engine.model.CompatibilityRules
import com.apkmodifier.app.engine.model.DexTemplateId
import com.apkmodifier.app.engine.model.ManifestComponentType
import com.apkmodifier.app.engine.model.ModificationRecipe
import com.apkmodifier.app.engine.model.ParameterInputType
import com.apkmodifier.app.engine.model.PatchExecutionResult
import com.apkmodifier.app.engine.model.ProcessingEvent
import com.apkmodifier.app.engine.model.RecipeOperation
import com.apkmodifier.app.engine.model.RecipeParameterSpec
import com.reandroid.apk.ApkModule
import com.reandroid.archive.ByteInputSource
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock
import com.reandroid.arsc.chunk.xml.ResXmlDocument
import com.reandroid.arsc.value.ResValue
import com.reandroid.arsc.value.ValueType
import com.reandroid.graphics.AndroidColor
import com.reandroid.xml.XMLFactory
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

class RealPatchEngineIntegrationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun buildValidSampleApk(
        targetPkg: String = "com.demo.player",
        includeQueriesAndEmpezar: Boolean = false
    ): Pair<File, ApkAnalysisResult> {
        val rawApkFile = tempFolder.newFile("sample_unsigned.apk")
        val signedApkFile = tempFolder.newFile("sample_input.apk")
        val smaliWorkDir = tempFolder.newFolder("smali_build_${System.nanoTime()}")

        val module = ApkModule()
        val table = com.reandroid.arsc.chunk.TableBlock()
        module.setTableBlock(table)
        val pkg = table.newPackage(0x7f, targetPkg)
        BinaryXmlEditor.ensureFramework(module)

        // Core resources matching AppCreator24 / ExoPlayer / Android tutorials
        pkg.getOrCreate("", "string", "app_name").setValueAsString("Demo Player")
        pkg.getOrCreate("", "color", "accent_material_light")
            .setValueAsColor(AndroidColor.parseHex("#FF195927"))
        pkg.getOrCreate("", "id", "exo_play").setValueAsBoolean(false)
        pkg.getOrCreate("", "id", "exo_pause").setValueAsBoolean(false)
        pkg.getOrCreate("", "id", "bottom_menu").setValueAsBoolean(false)

        val extraQueriesXml = if (includeQueriesAndEmpezar) {
            "<queries><package android:name=\"com.whatsapp\" /></queries>"
        } else {
            ""
        }

        // Manifest with launcher MainActivity + AppCreator24-style .t_video_playerjs activity
        val manifestXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android"
                package="$targetPkg"
                android:versionCode="21"
                android:versionName="9.8">
                <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="34" />
                $extraQueriesXml
                <application android:label="@string/app_name">
                    <activity android:name=".MainActivity" android:exported="true">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                    <activity android:name=".t_video_playerjs" android:exported="false" />
                </application>
            </manifest>
        """.trimIndent().trim()
        val manifest = AndroidManifestBlock()
        manifest.packageBlock = pkg
        manifest.parse(XMLFactory.newPullParser(manifestXml))
        manifest.fixNamespaces()
        manifest.autoSetAttributeNames()
        manifest.refreshFull()
        module.setManifest(manifest)

        // Compiled ExoPlayer control bar layout
        val exoControlXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                android:orientation="horizontal"
                android:background="#CC757575"
                android:layout_width="match_parent"
                android:layout_height="wrap_content">
                <ImageButton android:id="@id/exo_play" android:layout_width="48.0dip" android:layout_height="48.0dip" />
                <ImageButton android:id="@id/exo_pause" android:layout_width="48.0dip" android:layout_height="48.0dip" />
            </LinearLayout>
        """.trimIndent().trim()
        compileLayoutIntoModule(module, pkg, "res/layout/exo_playback_control_view.xml", "exo_playback_control_view", exoControlXml)

        // Compiled ExoPlayer overlay layout (for watermark tutorial)
        val tVideoExoXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
                android:layout_width="match_parent"
                android:layout_height="match_parent">
                <LinearLayout android:id="@id/bottom_menu"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content" />
            </FrameLayout>
        """.trimIndent().trim()
        compileLayoutIntoModule(module, pkg, "res/layout/t_video_exoplayer.xml", "t_video_exoplayer", tVideoExoXml)

        // Compile real classes.dex with MainActivity extending android.app.Activity
        val pkgPath = targetPkg.replace('.', '/')
        val mainActivitySmali = """
            .class public L$pkgPath/MainActivity;
            .super Landroid/app/Activity;
            .source "MainActivity.java"

            .method public constructor <init>()V
                .locals 0
                invoke-direct {p0}, Landroid/app/Activity;-><init>()V
                return-void
            .end method

            .method protected onCreate(Landroid/os/Bundle;)V
                .locals 0
                invoke-super {p0, p1}, Landroid/app/Activity;->onCreate(Landroid/os/Bundle;)V
                return-void
            .end method
        """.trimIndent().trim()
        val smaliFiles = mutableListOf("MainActivity.smali" to mainActivitySmali)
        if (includeQueriesAndEmpezar) {
            val empezarSmali = """
                .class public Ldevlibs/aplizlc/empezar;
                .super Landroid/app/Activity;
                .source "empezar.java"

                .method public constructor <init>()V
                    .locals 0
                    invoke-direct {p0}, Landroid/app/Activity;-><init>()V
                    return-void
                .end method

                .method private iniciar()V
                    .locals 0
                    return-void
                .end method

                .method protected preiniciar_3()V
                    .locals 1
                    const/4 v0, 0x1
                    invoke-direct {p0}, Ldevlibs/aplizlc/empezar;->iniciar()V
                    return-void
                .end method
            """.trimIndent().trim()
            smaliFiles += "empezar.smali" to empezarSmali
        }
        val dexBytes = DexPatchEngine.assembleSmaliToDex(
            smaliFiles,
            smaliWorkDir,
            "sample_main"
        )
        module.zipEntryMap.add(ByteInputSource(dexBytes, "classes.dex"))

        module.tableBlock?.refreshFull()
        module.keepTableBlockChanges()
        module.keepManifestChanges()
        module.uncompressedFiles.addPath("resources.arsc")
        module.getInputSource("resources.arsc")?.isUncompressed = true
        module.writeApk(rawApkFile)
        module.close()

        val signer = ApkSigningService(null)
        signer.signApk(rawApkFile, signedApkFile, 26)

        // Verify built sample APK has resources.arsc and all entries before running engine
        val zipEntries = ZipFile(signedApkFile).use { z -> z.entries().toList().map { "${it.name}:${it.size}:m=${it.method}" } }
        val verifyBuilt = ApkModule.loadApkFile(signedApkFile)
        val pkgListDesc = verifyBuilt.tableBlock?.listPackages()?.map { p ->
            "${p.id}:${p.name}:types=${p.types.asSequence().map { it.name }.toList()}:entries=${p.resources.asSequence().map { "${it.type}/${it.name}" }.toList()}"
        }.orEmpty()
        val builtMain = verifyBuilt.androidManifest?.mainActivityClassName
        val builtDex = verifyBuilt.listDexFiles().map { "${it.name}(alias=${it.alias},len=${it.length})" }
        verifyBuilt.close()
        require(pkgListDesc.any { it.contains("app_name") }) {
            "Sample APK missing app_name! zip=$zipEntries, pkgs=$pkgListDesc, mainAct=$builtMain, dex=$builtDex"
        }

        val summary = ApkArchiveInspector.inspect(signedApkFile)
        val analysis = ApkAnalysisResult(
            id = "test-apk-${System.nanoTime()}",
            fileName = "demo_player.apk",
            localFilePath = signedApkFile.absolutePath,
            sourceUri = null,
            fileSizeBytes = signedApkFile.length(),
            fileSha256 = summary.fileSha256,
            packageName = targetPkg,
            appLabel = "Demo Player",
            versionName = "9.8",
            versionCode = 21L,
            minSdk = 26,
            targetSdk = 34,
            signatureInfo = ApkSignatureInfo(true, "V1 + V2 + V3"),
            hasAndroidManifest = true,
            hasResourcesArsc = true,
            dexCount = 1,
            archiveEntryCount = summary.archiveEntryCount,
            nativeAbis = emptyList(),
            permissions = emptyList(),
            status = ApkAnalysisStatus.ANALYZED,
            analyzedAtEpochMs = System.currentTimeMillis()
        )
        return signedApkFile to analysis
    }

    private fun compileLayoutIntoModule(
        module: ApkModule,
        pkg: com.reandroid.arsc.chunk.PackageBlock,
        path: String,
        key: String,
        rawXml: String
    ) {
        val doc = ResXmlDocument()
        doc.packageBlock = pkg
        doc.parse(XMLFactory.newPullParser(rawXml))
        doc.fixNamespaces()
        doc.autoSetAttributeNames()
        doc.refreshFull()
        BinaryResourceEditor.putFileResource(
            apkModule = module,
            zipPath = path,
            resourceType = "layout",
            resourceKey = key,
            bytes = doc.bytes,
            overwriteExisting = true
        )
    }

    private fun createEngine(): RealPatchEngine {
        val exportsDir = tempFolder.newFolder("exports_${System.nanoTime()}")
        val keystoreFile = File(tempFolder.newFolder("ks_${System.nanoTime()}"), "wb.p12")
        return RealPatchEngine(
            exportsDirectory = exportsDir,
            signingService = ApkSigningService(keystoreFile)
        )
    }

    @Test
    fun `executes startup toast, network shield, vpn guard, manifest orientation, and signs valid APK`() = runTest {
        val (_, analysis) = buildValidSampleApk("com.demo.player")
        val engine = createEngine()
        val workDir = tempFolder.newFolder("work_dex")

        val recipe = ModificationRecipe(
            schemaVersion = 1,
            modificationId = "combined-core-patch",
            recipeVersion = "2.0.0",
            engineMinVersion = 2,
            sha256 = "a".repeat(64),
            compatibility = CompatibilityRules(
                targetPackages = listOf("*"),
                minAndroidSdk = 26,
                requiresResourcesArsc = true,
                requiresDex = true,
                requiredFiles = listOf("AndroidManifest.xml", "resources.arsc", "classes.dex")
            ),
            parameters = listOf(
                RecipeParameterSpec("toast_message", "Toast", ParameterInputType.TEXT, "Default Toast"),
                RecipeParameterSpec("cleartext_permitted", "Cleartext", ParameterInputType.BOOLEAN, "false"),
                RecipeParameterSpec("orientation", "Orientation", ParameterInputType.SELECT, "sensorLandscape")
            ),
            operations = listOf(
                RecipeOperation.DexInject(
                    targetPath = "classes.dex",
                    templateId = DexTemplateId.STARTUP_TOAST,
                    hookTarget = "launcher_or_application",
                    description = "Inject toast hook"
                ),
                RecipeOperation.ResourceReplace(
                    targetPath = "res/xml/network_security_config.xml",
                    resourceType = "xml",
                    resourceKey = "network_security_config",
                    payloadPreview = "<network-security-config><base-config cleartextTrafficPermitted=\"{{cleartext_permitted}}\"><trust-anchors><certificates src=\"system\" /></trust-anchors></base-config></network-security-config>",
                    description = "Write NSC"
                ),
                RecipeOperation.ManifestEdit(
                    elementTag = "application",
                    attribute = "android:usesCleartextTraffic",
                    value = "{{cleartext_permitted}}",
                    description = "Disable cleartext"
                ),
                RecipeOperation.ManifestEdit(
                    elementTag = "application",
                    attribute = "android:networkSecurityConfig",
                    value = "@xml/network_security_config",
                    description = "Attach NSC"
                ),
                RecipeOperation.ManifestEdit(
                    elementTag = "activity[@name='t_video_playerjs']",
                    attribute = "android:screenOrientation",
                    value = "{{orientation}}",
                    description = "Force sensorLandscape"
                ),
                RecipeOperation.ManifestAddComponent(
                    componentType = ManifestComponentType.USES_PERMISSION,
                    componentName = "android.permission.ACCESS_NETWORK_STATE",
                    description = "Network state perm"
                ),
                RecipeOperation.DexInject(
                    targetPath = "classes.dex",
                    templateId = DexTemplateId.VPN_GUARD_PROVIDER,
                    hookTarget = "provider",
                    description = "VPN guard provider"
                ),
                RecipeOperation.ManifestAddComponent(
                    componentType = ManifestComponentType.PROVIDER,
                    componentName = "{{PACKAGE_NAME}}.ApkModifierVpnGuardProvider",
                    authorities = "{{PACKAGE_NAME}}.apkmodifier.vpnguard",
                    exported = false,
                    initOrder = 19999999,
                    description = "Register VPN provider"
                )
            )
        )

        val events = engine.execute(
            apkAnalysis = analysis,
            recipe = recipe,
            modificationTitle = "Combined Binary Patch",
            workingDirectory = workDir,
            userParameters = mapOf(
                "toast_message" to "Hello from App Web Vortex!",
                "cleartext_permitted" to "false",
                "orientation" to "sensorLandscape",
                "vpn_warning_text" to "Disconnect VPN please"
            )
        ).toList()

        val result = events.filterIsInstance<ProcessingEvent.Completed>().single().result
        assertTrue("Expected Success but got $result", result is PatchExecutionResult.Success)
        val success = result as PatchExecutionResult.Success
        assertFalse(success.isSimulated)
        val outApk = File(success.outputApkPath)
        assertTrue(outApk.exists())

        // Verify signature V1/V2/V3 with official apksig verifier
        val verifyRes = ApkVerifier.Builder(outApk).setMinCheckedPlatformVersion(26).build().verify()
        assertTrue("Output APK failed signature check: ${verifyRes.allErrors}", verifyRes.isVerified)
        assertTrue(verifyRes.isVerifiedUsingV2Scheme)
        assertTrue(verifyRes.isVerifiedUsingV3Scheme)

        // Verify resources.arsc is uncompressed (Android R+ install requirement)
        ZipFile(outApk).use { zip ->
            val arscEntry = zip.getEntry("resources.arsc")
            assertNotNull(arscEntry)
            assertEquals(ZipEntry.STORED, arscEntry.method)
            assertNotNull(zip.getEntry("res/xml/network_security_config.xml"))
        }

        // Verify manifest attributes & provider
        val outModule = ApkModule.loadApkFile(outApk)
        val manifest = outModule.androidManifest
        assertTrue(manifest.usesPermissions.contains("android.permission.ACCESS_NETWORK_STATE"))
        val jsActivity = manifest.listActivities().first {
            AndroidManifestBlock.getAndroidNameValue(it).orEmpty().contains("t_video_playerjs")
        }
        val orientationAttr = jsActivity.searchAttributeByName("screenOrientation")
        assertEquals(6, orientationAttr.data) // 6 == sensorLandscape

        val providers = manifest.applicationElement.listElements("provider")
        assertTrue(providers.any {
            AndroidManifestBlock.getAndroidNameValue(it) == "com.demo.player.ApkModifierVpnGuardProvider"
        })
        outModule.close()

        // Verify DEX contains MainActivity hook, ToastHook + message, and VpnGuardProvider
        val dexContainer = DexFileFactory.loadDexContainer(outApk, Opcodes.forApi(26))
        val allClasses = dexContainer.dexEntryNames.flatMap { name ->
            dexContainer.getEntry(name)!!.dexFile.classes
        }
        assertTrue(allClasses.any { it.type == "Lcom/apkmodifier/runtime/ApkModifierToastHook;" })
        assertTrue(allClasses.any { it.type == "Lcom/demo/player/ApkModifierVpnGuardProvider;" })
        assertTrue(allClasses.any { it.type == "Lcom/demo/player/ApkModifierVpnMonitor;" })
        assertTrue(allClasses.any { it.type == "Lcom/demo/player/ApkModifierVpnNetCb;" })
        assertTrue(allClasses.any { it.type == "Lcom/demo/player/ApkModifierVpnLifecycle;" })

        val vpnMonitorClass = allClasses.first { it.type == "Lcom/demo/player/ApkModifierVpnMonitor;" }
        val monitorCalls = vpnMonitorClass.methods.first { it.name == "install" }
            .implementation!!.instructions
            .filterIsInstance<ReferenceInstruction>()
            .map { it.reference.toString() }
        assertTrue(monitorCalls.any { it.contains("registerNetworkCallback(") })
        assertTrue(monitorCalls.any { it.contains("removeCapability(") })
        assertTrue(monitorCalls.any { it.contains("registerActivityLifecycleCallbacks(") })

        val toastClass = allClasses.first { it.type == "Lcom/apkmodifier/runtime/ApkModifierToastHook;" }
        val toastStrings = toastClass.methods.first { it.name == "show" }
            .implementation!!.instructions
            .filter { it.opcode == Opcode.CONST_STRING }
            .map { (it as ReferenceInstruction).reference.toString() }
        assertTrue(toastStrings.contains("Hello from App Web Vortex!"))

        val mainActivity = allClasses.first { it.type == "Lcom/demo/player/MainActivity;" }
        val invokedRefs = mainActivity.methods.first { it.name == "onCreate" }
            .implementation!!.instructions
            .filterIsInstance<ReferenceInstruction>()
            .map { it.reference.toString() }
        val diagManifest = ApkModule.loadApkFile(outApk).use { m ->
            "pkg=${m.packageName}, mainAct=${m.androidManifest?.mainActivityClassName}, dexCount=${m.listDexFiles().size}"
        }
        assertTrue(
            "Expected ToastHook call in MainActivity.onCreate, got $invokedRefs ($diagManifest)",
            invokedRefs.any { it.contains("ApkModifierToastHook;->show(") }
        )
    }

    @Test
    fun `executes ARSC colors, PNG logo insertion, ExoPlayer XML buttons, and resource confusion`() = runTest {
        val (_, analysis) = buildValidSampleApk("com.demo.exo")
        val engine = createEngine()
        val workDir = tempFolder.newFolder("work_ui")
        val customPng = tempFolder.newFile("custom_logo.png").apply {
            writeBytes(BinaryResourceEditor.generateWorkbenchWatermarkPng())
        }

        val recipe = ModificationRecipe(
            schemaVersion = 1,
            modificationId = "combined-ui-res-patch",
            recipeVersion = "2.0.0",
            engineMinVersion = 2,
            sha256 = "b".repeat(64),
            compatibility = CompatibilityRules(
                targetPackages = listOf("*"),
                minAndroidSdk = 26,
                requiresResourcesArsc = true,
                requiresDex = false,
                requiredFiles = listOf(
                    "AndroidManifest.xml",
                    "resources.arsc",
                    "res/layout/exo_playback_control_view.xml",
                    "res/layout/t_video_exoplayer.xml"
                )
            ),
            operations = listOf(
                RecipeOperation.ResourceReplace(
                    targetPath = "res/values/colors.xml",
                    resourceType = "color",
                    resourceKey = "accent_material_light",
                    payloadPreview = "#FF38BDF8",
                    description = "Change loader accent color"
                ),
                RecipeOperation.XmlEdit(
                    targetPath = "res/layout/exo_playback_control_view.xml",
                    nodePath = "/LinearLayout",
                    attribute = "android:background",
                    newValue = "#80000000",
                    description = "Set control bar background"
                ),
                RecipeOperation.XmlInsert(
                    targetPath = "res/layout/exo_playback_control_view.xml",
                    parentPath = "LinearLayout",
                    afterId = "exo_play",
                    xmlSnippet = "<controls><ImageButton android:id=\"@id/exo_rew\" android:layout_width=\"48.0dip\" android:layout_height=\"48.0dip\" /><ImageButton android:id=\"@id/exo_ffwd\" android:layout_width=\"48.0dip\" android:layout_height=\"48.0dip\" /></controls>",
                    ensureResourceIds = listOf("id:exo_rew", "id:exo_ffwd"),
                    description = "Add 10s rewind & forward buttons"
                ),
                RecipeOperation.ResourceReplace(
                    targetPath = "res/drawable/am_watermark_logo.png",
                    resourceType = "drawable",
                    resourceKey = "am_watermark_logo",
                    payloadPreview = "{{logo_image}}",
                    description = "Package custom PNG watermark"
                ),
                RecipeOperation.XmlInsert(
                    targetPath = "res/layout/t_video_exoplayer.xml",
                    parentPath = "root",
                    afterId = "bottom_menu",
                    xmlSnippet = "<ImageView android:id=\"@id/iv_btn_fondo_b\" android:layout_width=\"70.0dip\" android:layout_height=\"50.0dip\" android:src=\"@drawable/am_watermark_logo\" />",
                    ensureResourceIds = listOf("id:iv_btn_fondo_b", "drawable:am_watermark_logo"),
                    description = "Insert watermark ImageView"
                ),
                RecipeOperation.XmlEdit(
                    targetPath = "res/values/strings.xml",
                    nodePath = "/resources/string[@name='app_name']",
                    attribute = "suffix",
                    newValue = " [Mod]",
                    description = "Append label tag"
                ),
                RecipeOperation.ResourceObfuscate(
                    targetPath = "resources.arsc",
                    prefix = "am_",
                    renameFiles = false,
                    description = "Confuse resource names without breaking file paths"
                )
            )
        )

        val events = engine.execute(
            apkAnalysis = analysis,
            recipe = recipe,
            modificationTitle = "UI & Resource Patch",
            workingDirectory = workDir,
            userAssetFiles = mapOf("logo_image" to customPng)
        ).toList()

        val result = events.filterIsInstance<ProcessingEvent.Completed>().single().result
        assertTrue("Expected Success but got $result", result is PatchExecutionResult.Success)
        val outApk = File((result as PatchExecutionResult.Success).outputApkPath)

        val verifyRes = ApkVerifier.Builder(outApk).setMinCheckedPlatformVersion(26).build().verify()
        assertTrue(verifyRes.isVerified)

        val outModule = ApkModule.loadApkFile(outApk)
        val pkg = BinaryResourceEditor.pickMainPackage(outModule.tableBlock)

        // Check resource names were obfuscated with `am_`
        val resList = pkg.resources.asSequence().toList()
        assertTrue(resList.isNotEmpty())
        assertTrue(resList.all { it.name.startsWith("am_") })

        // Confirm PNG was inserted intact at res/drawable/am_watermark_logo.png (file path kept)
        assertTrue(outModule.containsFile("res/drawable/am_watermark_logo.png"))

        // Confirm ExoPlayer layout now contains 4 child ImageButtons inside root LinearLayout
        val exoDoc = outModule.loadResXmlDocument("res/layout/exo_playback_control_view.xml")
        assertEquals(4, exoDoc.documentElement.elementsCount)
        val bgAttr = exoDoc.documentElement.searchAttributeByName("background")
        assertEquals(ValueType.COLOR_ARGB8, bgAttr.valueType)
        assertEquals(0x80000000.toInt(), bgAttr.data)

        // Confirm t_video_exoplayer layout now contains bottom_menu + iv_btn_fondo_b
        val overlayDoc = outModule.loadResXmlDocument("res/layout/t_video_exoplayer.xml")
        assertEquals(2, overlayDoc.documentElement.elementsCount)

        // Check color entry contains #FF38BDF8 even after obfuscation renamed keys
        val allColorValues = resList
            .filter { it.type == "color" }
            .flatMap { it.iterator().asSequence().toList() }
            .mapNotNull { it.resValue }
            .map { (it as ResValue).data }
        assertTrue(allColorValues.contains(0xFF38BDF8.toInt()))

        // Check updated app_name string kept `[Mod]`
        val allStrings = resList
            .filter { it.type == "string" }
            .flatMap { it.iterator().asSequence().toList() }
            .mapNotNull { it.valueAsString }
        assertTrue(allStrings.contains("Demo Player [Mod]"))

        outModule.close()
    }

    @Test
    fun `executes ENV_HARDENING_PROVIDER scrubbing DEX source names and registering guard provider`() = runTest {
        val (_, analysis) = buildValidSampleApk("com.demo.hardened")
        val engine = createEngine()
        val workDir = tempFolder.newFolder("work_harden")

        val recipe = ModificationRecipe(
            schemaVersion = 1,
            modificationId = "harden-env-test",
            recipeVersion = "2.0.0",
            engineMinVersion = 2,
            sha256 = "c".repeat(64),
            compatibility = CompatibilityRules(
                targetPackages = listOf("*"),
                minAndroidSdk = 26,
                requiresResourcesArsc = true,
                requiresDex = true,
                requiredFiles = listOf("AndroidManifest.xml", "resources.arsc", "classes.dex")
            ),
            operations = listOf(
                RecipeOperation.DexInject(
                    targetPath = "classes.dex",
                    templateId = DexTemplateId.ENV_HARDENING_PROVIDER,
                    hookTarget = "provider",
                    description = "Hardening guard & source scrub"
                )
            )
        )

        val events = engine.execute(
            apkAnalysis = analysis,
            recipe = recipe,
            modificationTitle = "Hardening Test",
            workingDirectory = workDir,
            userParameters = mapOf(
                "root_check" to "true",
                "emulator_check" to "true"
            )
        ).toList()

        val result = events.filterIsInstance<ProcessingEvent.Completed>().single().result
        assertTrue("Expected Success but got $result", result is PatchExecutionResult.Success)
        val outApk = File((result as PatchExecutionResult.Success).outputApkPath)

        val verifyRes = ApkVerifier.Builder(outApk).setMinCheckedPlatformVersion(26).build().verify()
        assertTrue(verifyRes.isVerified)

        val dexContainer = DexFileFactory.loadDexContainer(outApk, Opcodes.forApi(26))
        val entrySummary = dexContainer.dexEntryNames.map { name ->
            "$name->${dexContainer.getEntry(name)!!.dexFile.classes.map { it.type }}"
        }
        val classes = dexContainer.dexEntryNames.flatMap { name ->
            dexContainer.getEntry(name)!!.dexFile.classes
        }
        val mainActivity = classes.firstOrNull { it.type == "Lcom/demo/hardened/MainActivity;" }
            ?: error("Missing MainActivity in DEX container entries: $entrySummary")
        assertEquals(null, mainActivity.sourceFile)
        assertTrue("Missing EnvGuardProvider in $entrySummary", classes.any { it.type == "Lcom/demo/hardened/ApkModifierEnvGuardProvider;" })

        val outModule = ApkModule.loadApkFile(outApk)
        val appEl = outModule.androidManifest.applicationElement
        val providersDesc = appEl.elements.asSequence().map { el ->
            "${el.name}(name=${AndroidManifestBlock.getAndroidNameValue(el)}, attrs=${el.attributes.asSequence().map { "${it.name}=${it.valueAsString ?: it.decodeValue(false)}" }.toList()})"
        }.toList()
        val providers = appEl.elements.asSequence().filter { it.name == "provider" }.toList()
        assertTrue(
            "Missing ApkModifierEnvGuardProvider in manifest children: $providersDesc",
            providers.any {
                AndroidManifestBlock.getAndroidNameValue(it) == "com.demo.hardened.ApkModifierEnvGuardProvider"
            }
        )
        outModule.close()
    }

    @Test
    fun `executes 3-stage CAPTURE_GUARD_DIALOG with queries, dialog layout XML, dynamic IDs, and empezar hook`() = runTest {
        val (_, analysis) = buildValidSampleApk(
            targetPkg = "devlibs.aplizlc",
            includeQueriesAndEmpezar = true
        )
        val engine = createEngine()
        val workDir = tempFolder.newFolder("work_capture_guard")

        val capturePackages = listOf(
            "com.guoshi.httpcanary",
            "com.reqable.android",
            "com.emanuelef.remote_capture",
            "com.minhui.networkcapture",
            "app.greyshirts.sslcapture",
            "com.network.proxy",
            "tech.httptoolkit.android.v1",
            "com.proxyman.proxymanandroid"
        )

        val queryOps = capturePackages.map { pkg ->
            RecipeOperation.ManifestAddComponent(
                componentType = ManifestComponentType.QUERIES_PACKAGE,
                componentName = pkg,
                description = "Add $pkg to <queries>"
            )
        }

        val layoutSnippet =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>" +
                "<LinearLayout xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "android:layout_width=\"match_parent\" android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"24dp\" android:orientation=\"vertical\" " +
                "android:gravity=\"center_horizontal\" android:padding=\"24dp\" " +
                "android:background=\"#FFFFFFFF\">" +
                "<TextView android:layout_width=\"56dp\" android:layout_height=\"56dp\" " +
                "android:gravity=\"center\" android:text=\"!\" android:textColor=\"#FFFFFFFF\" " +
                "android:textSize=\"30sp\" android:textStyle=\"bold\" android:background=\"{{accent_color}}\" />" +
                "<TextView android:layout_width=\"match_parent\" android:layout_height=\"wrap_content\" " +
                "android:layout_marginTop=\"16dp\" android:gravity=\"center\" android:text=\"{{dialog_title}}\" " +
                "android:textColor=\"#FF1F1F1F\" android:textSize=\"22sp\" android:textStyle=\"bold\" />" +
                "<TextView android:layout_width=\"match_parent\" android:layout_height=\"wrap_content\" " +
                "android:layout_marginTop=\"12dp\" android:gravity=\"center\" android:text=\"{{dialog_subtitle}}\" " +
                "android:textColor=\"#FF5F6368\" android:textSize=\"15sp\" />" +
                "<TextView android:id=\"@+id/protection_app_name\" android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" android:layout_marginTop=\"6dp\" " +
                "android:gravity=\"center\" android:text=\"Network tool\" android:textColor=\"{{accent_color}}\" " +
                "android:textSize=\"18sp\" android:textStyle=\"bold\" />" +
                "<TextView android:layout_width=\"match_parent\" android:layout_height=\"wrap_content\" " +
                "android:layout_marginTop=\"16dp\" android:gravity=\"center\" android:text=\"{{dialog_hint}}\" " +
                "android:textColor=\"#FF5F6368\" android:textSize=\"14sp\" />" +
                "</LinearLayout>"

        val recipe = ModificationRecipe(
            schemaVersion = 1,
            modificationId = "capture-tool-blocker-dialog",
            recipeVersion = "2.2.0",
            engineMinVersion = 2,
            sha256 = "d".repeat(64),
            compatibility = CompatibilityRules(
                targetPackages = listOf("*"),
                minAndroidSdk = 26,
                requiresResourcesArsc = true,
                requiresDex = true,
                requiredFiles = listOf("AndroidManifest.xml", "resources.arsc", "classes.dex")
            ),
            operations = queryOps + listOf(
                RecipeOperation.ResourceReplace(
                    targetPath = "res/layout/dialog_protection.xml",
                    resourceType = "layout",
                    resourceKey = "dialog_protection",
                    payloadPreview = layoutSnippet,
                    description = "Compile protection layout"
                ),
                RecipeOperation.DexInject(
                    targetPath = "classes.dex",
                    templateId = DexTemplateId.CAPTURE_GUARD_DIALOG,
                    hookTarget = "empezar_or_launcher",
                    description = "Inject dynamic CaptureGuard"
                )
            )
        )

        val events = engine.execute(
            apkAnalysis = analysis,
            recipe = recipe,
            modificationTitle = "Sniffer Guard Dialog",
            workingDirectory = workDir,
            userParameters = mapOf(
                "dialog_title" to "Security Check",
                "dialog_subtitle" to "Incompatible tool found:",
                "dialog_hint" to "Remove the tool & reopen.",
                "dialog_exit_button" to "Exit App",
                "accent_color" to "#FFB91C1C"
            )
        ).toList()

        val result = events.filterIsInstance<ProcessingEvent.Completed>().single().result
        assertTrue("Expected Success but got $result", result is PatchExecutionResult.Success)
        val outApk = File((result as PatchExecutionResult.Success).outputApkPath)

        val verifyRes = ApkVerifier.Builder(outApk).setMinCheckedPlatformVersion(26).build().verify()
        assertTrue("Signature check failed: ${verifyRes.allErrors}", verifyRes.isVerified)

        val outModule = ApkModule.loadApkFile(outApk)
        val manifestEl = outModule.androidManifest.manifestElement
        val queriesEls = manifestEl.listElements("queries")
        assertEquals(1, queriesEls.size)
        val queryPackages = queriesEls.first().listElements("package")
            .mapNotNull { AndroidManifestBlock.getAndroidNameValue(it) }
        assertTrue("Existing whatsapp query missing: $queryPackages", queryPackages.contains("com.whatsapp"))
        capturePackages.forEach { pkg ->
            assertTrue("Missing <queries> package $pkg in $queryPackages", queryPackages.contains(pkg))
        }

        val pkgBlock = BinaryResourceEditor.pickMainPackage(outModule.tableBlock)
        val layoutResId = pkgBlock.resolveResourceId("layout", "dialog_protection")
        val appNameViewId = pkgBlock.resolveResourceId("id", "protection_app_name")
        assertTrue("layout/dialog_protection ID should be non-zero", layoutResId != 0)
        assertTrue("id/protection_app_name ID should be non-zero", appNameViewId != 0)

        assertTrue(outModule.containsFile("res/layout/dialog_protection.xml"))
        val dialogDoc = outModule.loadResXmlDocument("res/layout/dialog_protection.xml")
        val textViews = dialogDoc.documentElement.listElements("TextView")
        assertEquals(5, textViews.size)
        val dynamicTv = textViews[3]
        val idAttr = dynamicTv.idAttribute ?: dynamicTv.searchAttributeByName("id")
        assertNotNull("Expected android:id on protection_app_name TextView", idAttr)
        assertEquals(ValueType.REFERENCE, idAttr!!.valueType)
        assertEquals(appNameViewId, idAttr.data)
        outModule.close()

        val dexContainer = DexFileFactory.loadDexContainer(outApk, Opcodes.forApi(26))
        val classes = dexContainer.dexEntryNames.flatMap { name ->
            dexContainer.getEntry(name)!!.dexFile.classes
        }
        val guardClass = classes.firstOrNull { it.type == "Lcom/apkmodifier/runtime/ApkModifierCaptureGuard;" }
            ?: error("Missing ApkModifierCaptureGuard in output DEX")
        assertTrue(classes.any { it.type == "Lcom/apkmodifier/runtime/ApkModifierCaptureExitListener;" })
        assertTrue(classes.any { it.type == "Lcom/apkmodifier/runtime/ApkModifierCaptureLifecycle;" })

        val checkMethod = guardClass.methods.first { it.name == "checkAndShow" }
        val literals = checkMethod.implementation!!.instructions
            .filterIsInstance<NarrowLiteralInstruction>()
            .map { it.narrowLiteral }
        assertTrue("Guard DEX missing dynamic layoutResId 0x${Integer.toHexString(layoutResId)}", literals.contains(layoutResId))
        assertTrue("Guard DEX missing dynamic appNameViewId 0x${Integer.toHexString(appNameViewId)}", literals.contains(appNameViewId))

        val empezarClass = classes.first { it.type == "Ldevlibs/aplizlc/empezar;" }
        val preiniciar = empezarClass.methods.first { it.name == "preiniciar_3" }
        val insns = preiniciar.implementation!!.instructions.toList()
        val firstRef = (insns[0] as ReferenceInstruction).reference.toString()
        assertTrue("Expected entry hook at index 0, got $firstRef", firstRef.contains("ApkModifierCaptureGuard;->checkAndShow("))
        assertEquals(Opcode.MOVE_RESULT, insns[1].opcode)
        assertEquals(Opcode.IF_EQZ, insns[2].opcode)
        assertEquals(Opcode.RETURN_VOID, insns[3].opcode)
        val preservedIniciar = insns.filterIsInstance<ReferenceInstruction>()
            .any { it.reference.toString().contains("Ldevlibs/aplizlc/empezar;->iniciar()V") }
        assertTrue("Original preiniciar_3 body iniciar()V must remain preserved!", preservedIniciar)
    }
}

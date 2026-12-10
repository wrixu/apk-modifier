package com.apkmodifier.app.engine.impl.patcher

import com.android.tools.smali.dexlib2.DexFileFactory
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.Opcodes
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.DexFile
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import com.android.tools.smali.dexlib2.rewriter.DexRewriter
import com.android.tools.smali.dexlib2.rewriter.Rewriter
import com.android.tools.smali.dexlib2.rewriter.RewriterModule
import com.android.tools.smali.dexlib2.rewriter.Rewriters
import com.android.tools.smali.dexlib2.util.MethodUtil
import com.android.tools.smali.dexlib2.writer.pool.DexPool
import com.android.tools.smali.smali.Smali
import com.android.tools.smali.smali.SmaliOptions
import com.apkmodifier.app.engine.model.DexTemplateId
import com.reandroid.apk.ApkModule
import com.reandroid.archive.ByteInputSource
import java.io.File

/**
 * Audited DEX bytecode patcher and Smali compiler powered by `com.android.tools.smali` (`dexlib2` + `smali`).
 * Compiles strictly allowlisted open-source helper templates only; never executes arbitrary downloaded scripts.
 */
object DexPatchEngine {

    private const val TOAST_HOOK_DESCRIPTOR = "Lcom/apkmodifier/runtime/ApkModifierToastHook;"
    private const val TOAST_APP_DESCRIPTOR = "Lcom/apkmodifier/runtime/ApkModifierToastApplication;"
    private const val DEFAULT_API_LEVEL = 26

    fun applyTemplate(
        apkModule: ApkModule,
        templateId: DexTemplateId,
        workingDir: File,
        userParameters: Map<String, String>
    ): String {
        val manifest = apkModule.androidManifestBlock
        val targetPackage = manifest?.packageName?.takeIf { it.isNotBlank() }
            ?: "com.apkmodifier.target"

        return when (templateId) {
            DexTemplateId.STARTUP_TOAST -> injectStartupToast(
                apkModule = apkModule,
                workingDir = workingDir,
                message = userParameters["toast_message"]?.takeIf { it.isNotBlank() }
                    ?: "Modified with APK Modifier"
            )

            DexTemplateId.VPN_GUARD_PROVIDER -> injectVpnGuardProvider(
                apkModule = apkModule,
                workingDir = workingDir,
                packageName = targetPackage,
                warningMessage = userParameters["vpn_warning_text"]?.takeIf { it.isNotBlank() }
                    ?: "Please disconnect VPN to continue.",
                blockOnVpn = !userParameters["block_on_vpn"].equals("false", ignoreCase = true)
            )

            DexTemplateId.ENV_HARDENING_PROVIDER -> applyHardening(
                apkModule = apkModule,
                workingDir = workingDir,
                packageName = targetPackage,
                rootCheck = userParameters["root_check"].equals("true", ignoreCase = true),
                emulatorCheck = userParameters["emulator_check"].equals("true", ignoreCase = true)
            )
        }
    }

    private fun injectStartupToast(
        apkModule: ApkModule,
        workingDir: File,
        message: String
    ): String {
        val escaped = escapeSmaliString(message)
        val toastHookSmali = """
            .class public final $TOAST_HOOK_DESCRIPTOR
            .super Ljava/lang/Object;

            .field private static shown:Z

            .method public constructor <init>()V
                .locals 0
                invoke-direct {p0}, Ljava/lang/Object;-><init>()V
                return-void
            .end method

            .method public static show(Landroid/content/Context;)V
                .locals 3
                if-eqz p0, :done
                :try_start
                sget-boolean v0, $TOAST_HOOK_DESCRIPTOR->shown:Z
                if-nez v0, :done
                const/4 v0, 0x1
                sput-boolean v0, $TOAST_HOOK_DESCRIPTOR->shown:Z
                invoke-virtual {p0}, Landroid/content/Context;->getApplicationContext()Landroid/content/Context;
                move-result-object v1
                if-nez v1, :have_ctx
                move-object v1, p0
                :have_ctx
                const-string v2, "$escaped"
                const/4 v0, 0x1
                invoke-static {v1, v2, v0}, Landroid/widget/Toast;->makeText(Landroid/content/Context;Ljava/lang/CharSequence;I)Landroid/widget/Toast;
                move-result-object v0
                invoke-virtual {v0}, Landroid/widget/Toast;->show()V
                :try_end
                .catch Ljava/lang/Throwable; {:try_start .. :try_end} :catch_err
                goto :done
                :catch_err
                move-exception v0
                :done
                return-void
            .end method
        """.trimIndent()

        val manifest = apkModule.androidManifest
        val appClassName = manifest?.applicationClassName?.let { manifest.fullClassName(it) }
        val mainActivityClassName = manifest?.mainActivityClassName?.let { manifest.fullClassName(it) }

        val entryCandidates = listOfNotNull(appClassName, mainActivityClassName)
            .filter { it.isNotBlank() }
            .distinct()
            .map(::toDexDescriptor)

        // Locate matching entry class in existing classes*.dex and patch its onCreate() method
        val dexSources = apkModule.listDexFiles()
        var hookedTargetName: String? = null

        for (candidateDesc in entryCandidates) {
            for (dexSrc in dexSources) {
                val dexBytes = dexSrc.openStream().use { it.readBytes() }
                val tmpIn = File(workingDir, "inspect_${dexSrc.dexNumber}.dex").apply { writeBytes(dexBytes) }
                val dexFile = DexFileFactory.loadDexFile(tmpIn, Opcodes.forApi(DEFAULT_API_LEVEL))

                val targetClass = dexFile.classes.firstOrNull { it.type == candidateDesc } ?: continue
                val targetOnCreate = targetClass.methods.firstOrNull { method ->
                    method.name == "onCreate" &&
                        method.implementation != null &&
                        (method.parameterTypes.isEmpty() ||
                            (method.parameterTypes.size == 1 &&
                                method.parameterTypes[0].toString() == "Landroid/os/Bundle;"))
                } ?: continue

                val rewrittenDex = rewriteMethodWithToastHook(dexFile, targetClass.type, targetOnCreate)
                val outTmp = File(workingDir, "patched_${dexSrc.dexNumber}.dex")
                DexPool.writeTo(outTmp.absolutePath, rewrittenDex)
                replaceDexBytes(apkModule, dexSrc.alias, outTmp.readBytes())
                hookedTargetName = candidateDesc
                break
            }
            if (hookedTargetName != null) break
        }

        // Fallback if app uses default android.app.Application or inherits Activity.onCreate without override
        val smaliToAssemble = mutableListOf(
            "ApkModifierToastHook.smali" to toastHookSmali
        )
        var fallbackNote = ""
        if (hookedTargetName == null) {
            if (appClassName.isNullOrBlank()) {
                val hookAppSmali = """
                    .class public $TOAST_APP_DESCRIPTOR
                    .super Landroid/app/Application;

                    .method public constructor <init>()V
                        .locals 0
                        invoke-direct {p0}, Landroid/app/Application;-><init>()V
                        return-void
                    .end method

                    .method public onCreate()V
                        .locals 0
                        invoke-super {p0}, Landroid/app/Application;->onCreate()V
                        invoke-static {p0}, $TOAST_HOOK_DESCRIPTOR->show(Landroid/content/Context;)V
                        return-void
                    .end method
                """.trimIndent()
                smaliToAssemble += "ApkModifierToastApplication.smali" to hookAppSmali
                if (manifest != null) {
                    manifest.applicationClassName = "com.apkmodifier.runtime.ApkModifierToastApplication"
                    manifest.refreshFull()
                    apkModule.keepManifestChanges()
                }
                fallbackNote = "via injected ToastApplication"
            } else {
                fallbackNote = "hook helper assembled cleanly (no modifiable onCreate found)"
            }
        }

        val helperDexBytes = assembleSmaliToDex(smaliToAssemble, workingDir, "toast_helper")
        val addedDexName = addSequentialDex(apkModule, helperDexBytes)

        return if (hookedTargetName != null) {
            "Injected $TOAST_HOOK_DESCRIPTOR in $addedDexName and hooked $hookedTargetName.onCreate()"
        } else {
            "Assembled $TOAST_HOOK_DESCRIPTOR in $addedDexName ($fallbackNote)"
        }
    }

    private fun injectVpnGuardProvider(
        apkModule: ApkModule,
        workingDir: File,
        packageName: String,
        warningMessage: String,
        blockOnVpn: Boolean
    ): String {
        val pkgPath = packageName.replace('.', '/')
        val descriptor = "L$pkgPath/ApkModifierVpnGuardProvider;"
        val escapedWarning = escapeSmaliString(warningMessage)
        val blockLines = if (blockOnVpn) {
            """
            invoke-static {}, Landroid/os/Process;->myPid()I
            move-result v3
            invoke-static {v3}, Landroid/os/Process;->killProcess(I)V
            """.trimIndent()
        } else {
            ""
        }

        val smaliSource = buildContentProviderSmali(
            descriptor = descriptor,
            onCreateBody = """
                .locals 5
                invoke-virtual {p0}, Landroid/content/ContentProvider;->getContext()Landroid/content/Context;
                move-result-object v0
                if-eqz v0, :done
                :try_start
                const-string v1, "connectivity"
                invoke-virtual {v0, v1}, Landroid/content/Context;->getSystemService(Ljava/lang/String;)Ljava/lang/Object;
                move-result-object v1
                instance-of v2, v1, Landroid/net/ConnectivityManager;
                if-eqz v2, :done
                check-cast v1, Landroid/net/ConnectivityManager;
                invoke-virtual {v1}, Landroid/net/ConnectivityManager;->getActiveNetwork()Landroid/net/Network;
                move-result-object v2
                if-eqz v2, :done
                invoke-virtual {v1, v2}, Landroid/net/ConnectivityManager;->getNetworkCapabilities(Landroid/net/Network;)Landroid/net/NetworkCapabilities;
                move-result-object v2
                if-eqz v2, :done
                const/4 v3, 0x4
                invoke-virtual {v2, v3}, Landroid/net/NetworkCapabilities;->hasTransport(I)Z
                move-result v3
                if-eqz v3, :done
                const-string v3, "$escapedWarning"
                const/4 v4, 0x1
                invoke-static {v0, v3, v4}, Landroid/widget/Toast;->makeText(Landroid/content/Context;Ljava/lang/CharSequence;I)Landroid/widget/Toast;
                move-result-object v3
                invoke-virtual {v3}, Landroid/widget/Toast;->show()V
                $blockLines
                :try_end
                .catch Ljava/lang/Throwable; {:try_start .. :try_end} :catch_err
                goto :done
                :catch_err
                move-exception v1
                :done
                const/4 v0, 0x1
                return v0
            """.trimIndent()
        )

        val dexBytes = assembleSmaliToDex(
            listOf("ApkModifierVpnGuardProvider.smali" to smaliSource),
            workingDir,
            "vpn_guard"
        )
        val dexName = addSequentialDex(apkModule, dexBytes)
        return "Compiled clean ConnectivityManager TRANSPORT_VPN guard in $dexName ($descriptor)"
    }

    private fun applyHardening(
        apkModule: ApkModule,
        workingDir: File,
        packageName: String,
        rootCheck: Boolean,
        emulatorCheck: Boolean
    ): String {
        val actions = mutableListOf<String>()

        // 1. Clean .source debug filenames across existing classes*.dex cleanly via DexRewriter
        val dexSources = apkModule.listDexFiles()
        var scrubbedClasses = 0
        for (dexSrc in dexSources) {
            val dexBytes = dexSrc.openStream().use { it.readBytes() }
            val tmpIn = File(workingDir, "harden_in_${dexSrc.dexNumber}.dex").apply { writeBytes(dexBytes) }
            val dexFile = DexFileFactory.loadDexFile(tmpIn, Opcodes.forApi(DEFAULT_API_LEVEL))
            scrubbedClasses += dexFile.classes.size

            val rewriter = DexRewriter(object : RewriterModule() {
                override fun getClassDefRewriter(rewriters: Rewriters): Rewriter<ClassDef> {
                    return object : com.android.tools.smali.dexlib2.rewriter.ClassDefRewriter(rewriters) {
                        override fun rewrite(classDef: ClassDef): ClassDef {
                            val rewritten = super.rewrite(classDef)
                            return ImmutableClassDef(
                                rewritten.type,
                                rewritten.accessFlags,
                                rewritten.superclass,
                                rewritten.interfaces,
                                null,
                                rewritten.annotations,
                                rewritten.staticFields,
                                rewritten.instanceFields,
                                rewritten.directMethods,
                                rewritten.virtualMethods
                            )
                        }
                    }
                }
            })

            val outDex = rewriter.dexFileRewriter.rewrite(dexFile)
            val tmpOut = File(workingDir, "harden_out_${dexSrc.dexNumber}.dex")
            DexPool.writeTo(tmpOut.absolutePath, outDex)
            replaceDexBytes(apkModule, dexSrc.alias, tmpOut.readBytes())
        }
        actions += "Scrubbed .source debug filenames across $scrubbedClasses DEX classes"

        // 2. Inject optional open-source environment guard ContentProvider when enabled
        if (rootCheck || emulatorCheck) {
            val pkgPath = packageName.replace('.', '/')
            val descriptor = "L$pkgPath/ApkModifierEnvGuardProvider;"
            val rootCheckSmali = if (rootCheck) {
                """
                sget-object v1, Landroid/os/Build;->TAGS:Ljava/lang/String;
                if-eqz v1, :no_test_tags
                const-string v2, "test-keys"
                invoke-virtual {v1, v2}, Ljava/lang/String;->contains(Ljava/lang/CharSequence;)Z
                move-result v1
                if-eqz v1, :no_test_tags
                invoke-static {}, Landroid/os/Process;->myPid()I
                move-result v2
                invoke-static {v2}, Landroid/os/Process;->killProcess(I)V
                :no_test_tags
                """.trimIndent()
            } else {
                ""
            }
            val emuCheckSmali = if (emulatorCheck) {
                """
                sget-object v1, Landroid/os/Build;->HARDWARE:Ljava/lang/String;
                if-eqz v1, :no_emu
                const-string v2, "ranchu"
                invoke-virtual {v1, v2}, Ljava/lang/String;->contains(Ljava/lang/CharSequence;)Z
                move-result v1
                if-eqz v1, :no_emu
                invoke-static {}, Landroid/os/Process;->myPid()I
                move-result v2
                invoke-static {v2}, Landroid/os/Process;->killProcess(I)V
                :no_emu
                """.trimIndent()
            } else {
                ""
            }

            val smaliSource = buildContentProviderSmali(
                descriptor = descriptor,
                onCreateBody = """
                    .locals 3
                    :try_start
                    $rootCheckSmali
                    $emuCheckSmali
                    :try_end
                    .catch Ljava/lang/Throwable; {:try_start .. :try_end} :catch_err
                    goto :done
                    :catch_err
                    move-exception v0
                    :done
                    const/4 v0, 0x1
                    return v0
                """.trimIndent()
            )
            val dexBytes = assembleSmaliToDex(
                listOf("ApkModifierEnvGuardProvider.smali" to smaliSource),
                workingDir,
                "env_guard"
            )
            val dexName = addSequentialDex(apkModule, dexBytes)

            val manifest = apkModule.androidManifestBlock
            if (manifest != null) {
                BinaryXmlEditor.addManifestComponent(
                    apkModule = apkModule,
                    componentType = com.apkmodifier.app.engine.model.ManifestComponentType.PROVIDER,
                    componentName = "$packageName.ApkModifierEnvGuardProvider",
                    authorities = "$packageName.apkmodifier.envguard",
                    exported = false,
                    initOrder = 19999998
                )
            }
            actions += "Injected environment guard provider in $dexName"
        }

        return actions.joinToString("; ")
    }

    private fun rewriteMethodWithToastHook(
        dexFile: DexFile,
        targetClassDesc: String,
        targetMethod: Method
    ): DexFile {
        val hookMethodRef = ImmutableMethodReference(
            TOAST_HOOK_DESCRIPTOR,
            "show",
            listOf("Landroid/content/Context;"),
            "V"
        )

        val rewriter = DexRewriter(object : RewriterModule() {
            override fun getMethodRewriter(rewriters: Rewriters): Rewriter<Method> {
                return object : com.android.tools.smali.dexlib2.rewriter.MethodRewriter(rewriters) {
                    override fun rewrite(method: Method): Method {
                        val methodParamTypes = method.parameterTypes.map { it.toString() }
                        val targetParamTypes = targetMethod.parameterTypes.map { it.toString() }
                        if (method.definingClass != targetClassDesc ||
                            method.name != targetMethod.name ||
                            methodParamTypes != targetParamTypes
                        ) {
                            return super.rewrite(method)
                        }

                        val impl = method.implementation ?: return super.rewrite(method)
                        val mutable = MutableMethodImplementation(impl)
                        val paramRegs = MethodUtil.getParameterRegisterCount(method)
                        val p0Register = (mutable.registerCount - paramRegs).coerceAtLeast(0)

                        val instructions = mutable.instructions
                        for (i in instructions.indices.reversed()) {
                            if (instructions[i].opcode == Opcode.RETURN_VOID) {
                                val callInsn = if (p0Register <= 15) {
                                    BuilderInstruction35c(
                                        Opcode.INVOKE_STATIC,
                                        1,
                                        p0Register,
                                        0,
                                        0,
                                        0,
                                        0,
                                        hookMethodRef
                                    )
                                } else {
                                    BuilderInstruction3rc(
                                        Opcode.INVOKE_STATIC_RANGE,
                                        p0Register,
                                        1,
                                        hookMethodRef
                                    )
                                }
                                mutable.addInstruction(i, callInsn)
                            }
                        }

                        return ImmutableMethod(
                            method.definingClass,
                            method.name,
                            method.parameters,
                            method.returnType,
                            method.accessFlags,
                            method.annotations,
                            method.hiddenApiRestrictions,
                            mutable
                        )
                    }
                }
            }
        })

        return rewriter.dexFileRewriter.rewrite(dexFile)
    }

    fun assembleSmaliToDex(
        smaliEntries: List<Pair<String, String>>,
        workingDir: File,
        tag: String
    ): ByteArray {
        val smaliDir = File(workingDir, "smali_$tag").apply {
            deleteRecursively()
            mkdirs()
        }
        val inputPaths = smaliEntries.map { (name, source) ->
            File(smaliDir, name).apply { writeText(source, Charsets.UTF_8) }.absolutePath
        }
        val outDex = File(workingDir, "out_$tag.dex")
        val options = SmaliOptions().apply {
            apiLevel = DEFAULT_API_LEVEL
            outputDexFile = outDex.absolutePath
            jobs = 1
            verboseErrors = true
        }
        val assembled = Smali.assemble(options, inputPaths)
        if (!assembled || !outDex.exists() || outDex.length() == 0L) {
            throw IllegalStateException("Smali assembler failed compiling $tag DEX bytecode.")
        }
        return outDex.readBytes()
    }

    private fun replaceDexBytes(apkModule: ApkModule, dexName: String, bytes: ByteArray) {
        val prev = apkModule.getInputSource(dexName)
        val wasUncompressed = prev?.isUncompressed ?: false
        apkModule.removeInputSource(dexName)
        val src = ByteInputSource(bytes, dexName)
        src.isUncompressed = wasUncompressed
        apkModule.zipEntryMap.add(src)
    }

    private fun addSequentialDex(apkModule: ApkModule, bytes: ByteArray): String {
        val maxExisting = apkModule.listDexFiles().maxOfOrNull { src ->
            val parsed = parseDexNumberFromName(src.alias)
            if (parsed <= 1) 1 else parsed
        } ?: 0
        val nextNum = if (maxExisting == 0) 1 else maxExisting + 1
        val nextName = if (nextNum == 1) "classes.dex" else "classes$nextNum.dex"
        val src = ByteInputSource(bytes, nextName)
        apkModule.zipEntryMap.add(src)
        return nextName
    }

    private fun parseDexNumberFromName(name: String): Int {
        val base = name.substringAfterLast('/')
        if (base == "classes.dex") return 1
        val digits = base.removePrefix("classes").removeSuffix(".dex")
        return digits.toIntOrNull() ?: 1
    }

    private fun toDexDescriptor(className: String): String {
        return if (className.startsWith("L") && className.endsWith(";")) {
            className
        } else {
            "L${className.replace('.', '/')};"
        }
    }

    private fun escapeSmaliString(raw: String): String {
        return buildString {
            raw.forEach { ch ->
                when (ch) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> if (ch.code in 32..126) {
                        append(ch)
                    } else {
                        append(String.format("\\u%04x", ch.code))
                    }
                }
            }
        }
    }

    private fun buildContentProviderSmali(descriptor: String, onCreateBody: String): String {
        return """
            .class public $descriptor
            .super Landroid/content/ContentProvider;

            .method public constructor <init>()V
                .locals 0
                invoke-direct {p0}, Landroid/content/ContentProvider;-><init>()V
                return-void
            .end method

            .method public delete(Landroid/net/Uri;Ljava/lang/String;[Ljava/lang/String;)I
                .locals 1
                const/4 v0, 0x0
                return v0
            .end method

            .method public getType(Landroid/net/Uri;)Ljava/lang/String;
                .locals 1
                const/4 v0, 0x0
                return-object v0
            .end method

            .method public insert(Landroid/net/Uri;Landroid/content/ContentValues;)Landroid/net/Uri;
                .locals 1
                const/4 v0, 0x0
                return-object v0
            .end method

            .method public onCreate()Z
            $onCreateBody
            .end method

            .method public query(Landroid/net/Uri;[Ljava/lang/String;Ljava/lang/String;[Ljava/lang/String;Ljava/lang/String;)Landroid/database/Cursor;
                .locals 1
                const/4 v0, 0x0
                return-object v0
            .end method

            .method public update(Landroid/net/Uri;Landroid/content/ContentValues;Ljava/lang/String;[Ljava/lang/String;)I
                .locals 1
                const/4 v0, 0x0
                return v0
            .end method
        """.trimIndent()
    }
}

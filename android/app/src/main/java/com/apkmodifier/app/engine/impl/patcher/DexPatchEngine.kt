package com.apkmodifier.app.engine.impl.patcher

import com.android.tools.smali.dexlib2.DexFileFactory
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.Opcodes
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t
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
    private const val CAPTURE_GUARD_DESCRIPTOR = "Lcom/apkmodifier/runtime/ApkModifierCaptureGuard;"
    private const val CAPTURE_EXIT_DESCRIPTOR = "Lcom/apkmodifier/runtime/ApkModifierCaptureExitListener;"
    private const val CAPTURE_LC_DESCRIPTOR = "Lcom/apkmodifier/runtime/ApkModifierCaptureLifecycle;"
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

            DexTemplateId.CAPTURE_GUARD_DIALOG -> injectCaptureGuardDialog(
                apkModule = apkModule,
                workingDir = workingDir,
                dialogTitle = userParameters["dialog_title"]?.takeIf { it.isNotBlank() }
                    ?: "حماية المحتوى",
                dialogSubtitle = userParameters["dialog_subtitle"]?.takeIf { it.isNotBlank() }
                    ?: "تم اكتشاف تطبيق غير متوافق:",
                dialogHint = userParameters["dialog_hint"]?.takeIf { it.isNotBlank() }
                    ?: "احذف التطبيق أو عطله ثم أعد فتح التطبيق.",
                exitButtonLabel = userParameters["dialog_exit_button"]?.takeIf { it.isNotBlank() }
                    ?: "خروج"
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
        val providerDesc = "L$pkgPath/ApkModifierVpnGuardProvider;"
        val monitorDesc = "L$pkgPath/ApkModifierVpnMonitor;"
        val netCbDesc = "L$pkgPath/ApkModifierVpnNetCb;"
        val lifecycleDesc = "L$pkgPath/ApkModifierVpnLifecycle;"
        val enforceTaskDesc = "L$pkgPath/ApkModifierVpnEnforceTask;"
        val killTaskDesc = "L$pkgPath/ApkModifierVpnKillTask;"
        val escapedWarning = escapeSmaliString(warningMessage)

        val providerSmali = buildContentProviderSmali(
            descriptor = providerDesc,
            onCreateBody = """
                .locals 1
                invoke-virtual {p0}, Landroid/content/ContentProvider;->getContext()Landroid/content/Context;
                move-result-object v0
                if-eqz v0, :done
                invoke-static {v0}, $monitorDesc->install(Landroid/content/Context;)V
                :done
                const/4 v0, 0x1
                return v0
            """.trimIndent()
        )

        val blockSmaliBlock = if (blockOnVpn) {
            """
            :try_block
            sget-object v1, $monitorDesc->currentActivity:Ljava/lang/ref/WeakReference;
            if-eqz v1, :schedule_kill
            invoke-virtual {v1}, Ljava/lang/ref/WeakReference;->get()Ljava/lang/Object;
            move-result-object v1
            instance-of v2, v1, Landroid/app/Activity;
            if-eqz v2, :schedule_kill
            check-cast v1, Landroid/app/Activity;
            invoke-virtual {v1}, Landroid/app/Activity;->isFinishing()Z
            move-result v2
            if-nez v2, :schedule_kill
            invoke-virtual {v1}, Landroid/app/Activity;->finishAffinity()V
            :schedule_kill
            new-instance v1, Landroid/os/Handler;
            invoke-static {}, Landroid/os/Looper;->getMainLooper()Landroid/os/Looper;
            move-result-object v2
            invoke-direct {v1, v2}, Landroid/os/Handler;-><init>(Landroid/os/Looper;)V
            new-instance v2, $killTaskDesc
            invoke-direct {v2}, $killTaskDesc-><init>()V
            const-wide/16 v3, 0x258
            invoke-virtual {v1, v2, v3, v4}, Landroid/os/Handler;->postDelayed(Ljava/lang/Runnable;J)Z
            :try_block_end
            .catch Ljava/lang/Throwable; {:try_block .. :try_block_end} :done_enforce
            """.trimIndent()
        } else {
            ""
        }

        val monitorSmali = """
            .class public final $monitorDesc
            .super Ljava/lang/Object;

            .field private static installed:Z
            .field private static appContext:Landroid/content/Context;
            .field private static currentActivity:Ljava/lang/ref/WeakReference;
            .field private static lastWarnMs:J

            .method public constructor <init>()V
                .locals 0
                invoke-direct {p0}, Ljava/lang/Object;-><init>()V
                return-void
            .end method

            .method public static install(Landroid/content/Context;)V
                .locals 5
                if-nez p0, :have_param
                return-void
                :have_param
                invoke-virtual {p0}, Landroid/content/Context;->getApplicationContext()Landroid/content/Context;
                move-result-object v0
                if-nez v0, :ctx_ready
                move-object v0, p0
                :ctx_ready
                sput-object v0, $monitorDesc->appContext:Landroid/content/Context;
                invoke-static {v0}, $monitorDesc->checkAndEnforce(Landroid/content/Context;)V
                sget-boolean v1, $monitorDesc->installed:Z
                if-eqz v1, :do_install
                return-void
                :do_install
                const/4 v1, 0x1
                sput-boolean v1, $monitorDesc->installed:Z

                :try_net_start
                const-string v1, "connectivity"
                invoke-virtual {v0, v1}, Landroid/content/Context;->getSystemService(Ljava/lang/String;)Ljava/lang/Object;
                move-result-object v1
                instance-of v2, v1, Landroid/net/ConnectivityManager;
                if-eqz v2, :after_net
                check-cast v1, Landroid/net/ConnectivityManager;
                new-instance v2, $netCbDesc
                invoke-direct {v2}, $netCbDesc-><init>()V

                new-instance v3, Landroid/net/NetworkRequest${'$'}Builder;
                invoke-direct {v3}, Landroid/net/NetworkRequest${'$'}Builder;-><init>()V
                const/4 v4, 0x4
                invoke-virtual {v3, v4}, Landroid/net/NetworkRequest${'$'}Builder;->addTransportType(I)Landroid/net/NetworkRequest${'$'}Builder;
                # Builder enables NET_CAPABILITY_NOT_VPN (15) by default; remove it so VPN networks match
                const/16 v4, 0xf
                invoke-virtual {v3, v4}, Landroid/net/NetworkRequest${'$'}Builder;->removeCapability(I)Landroid/net/NetworkRequest${'$'}Builder;
                invoke-virtual {v3}, Landroid/net/NetworkRequest${'$'}Builder;->build()Landroid/net/NetworkRequest;
                move-result-object v3
                invoke-virtual {v1, v3, v2}, Landroid/net/ConnectivityManager;->registerNetworkCallback(Landroid/net/NetworkRequest;Landroid/net/ConnectivityManager${'$'}NetworkCallback;)V

                :try_def_start
                invoke-virtual {v1, v2}, Landroid/net/ConnectivityManager;->registerDefaultNetworkCallback(Landroid/net/ConnectivityManager${'$'}NetworkCallback;)V
                :try_def_end
                .catch Ljava/lang/Throwable; {:try_def_start .. :try_def_end} :after_net
                :try_net_end
                .catch Ljava/lang/Throwable; {:try_net_start .. :try_net_end} :after_net

                :after_net
                :try_lc_start
                instance-of v1, v0, Landroid/app/Application;
                if-eqz v1, :done_install
                check-cast v0, Landroid/app/Application;
                new-instance v1, $lifecycleDesc
                invoke-direct {v1}, $lifecycleDesc-><init>()V
                invoke-virtual {v0, v1}, Landroid/app/Application;->registerActivityLifecycleCallbacks(Landroid/app/Application${'$'}ActivityLifecycleCallbacks;)V
                :try_lc_end
                .catch Ljava/lang/Throwable; {:try_lc_start .. :try_lc_end} :done_install

                :done_install
                return-void
            .end method

            .method public static onActivityActive(Landroid/app/Activity;)V
                .locals 1
                if-eqz p0, :done
                new-instance v0, Ljava/lang/ref/WeakReference;
                invoke-direct {v0, p0}, Ljava/lang/ref/WeakReference;-><init>(Ljava/lang/Object;)V
                sput-object v0, $monitorDesc->currentActivity:Ljava/lang/ref/WeakReference;
                invoke-static {p0}, $monitorDesc->checkAndEnforce(Landroid/content/Context;)V
                :done
                return-void
            .end method

            .method public static clearActivityIfMatch(Landroid/app/Activity;)V
                .locals 2
                sget-object v0, $monitorDesc->currentActivity:Ljava/lang/ref/WeakReference;
                if-eqz v0, :done
                invoke-virtual {v0}, Ljava/lang/ref/WeakReference;->get()Ljava/lang/Object;
                move-result-object v1
                if-ne v1, p0, :done
                const/4 v0, 0x0
                sput-object v0, $monitorDesc->currentActivity:Ljava/lang/ref/WeakReference;
                :done
                return-void
            .end method

            .method public static isVpnActive(Landroid/content/Context;)Z
                .locals 6
                const/4 v0, 0x0
                if-nez p0, :have_ctx
                return v0
                :have_ctx
                :try_cm_start
                const-string v1, "connectivity"
                invoke-virtual {p0, v1}, Landroid/content/Context;->getSystemService(Ljava/lang/String;)Ljava/lang/Object;
                move-result-object v1
                instance-of v2, v1, Landroid/net/ConnectivityManager;
                if-nez v2, :cm_ok
                return v0
                :cm_ok
                check-cast v1, Landroid/net/ConnectivityManager;

                :try_all_start
                invoke-virtual {v1}, Landroid/net/ConnectivityManager;->getAllNetworks()[Landroid/net/Network;
                move-result-object v2
                if-eqz v2, :try_active
                array-length v3, v2
                const/4 v4, 0x0
                :loop_nets
                if-ge v4, v3, :try_active
                aget-object v5, v2, v4
                if-eqz v5, :next_net
                invoke-virtual {v1, v5}, Landroid/net/ConnectivityManager;->getNetworkCapabilities(Landroid/net/Network;)Landroid/net/NetworkCapabilities;
                move-result-object v5
                if-eqz v5, :next_net
                const/4 v0, 0x4
                invoke-virtual {v5, v0}, Landroid/net/NetworkCapabilities;->hasTransport(I)Z
                move-result v0
                if-eqz v0, :next_net
                const/4 v0, 0x1
                return v0
                :next_net
                add-int/lit8 v4, v4, 0x1
                goto :loop_nets
                :try_all_end
                .catch Ljava/lang/Throwable; {:try_all_start .. :try_all_end} :catch_all
                :catch_all
                const/4 v0, 0x0

                :try_active
                const/4 v0, 0x0
                invoke-virtual {v1}, Landroid/net/ConnectivityManager;->getActiveNetwork()Landroid/net/Network;
                move-result-object v2
                if-eqz v2, :done_false
                invoke-virtual {v1, v2}, Landroid/net/ConnectivityManager;->getNetworkCapabilities(Landroid/net/Network;)Landroid/net/NetworkCapabilities;
                move-result-object v2
                if-eqz v2, :done_false
                const/4 v3, 0x4
                invoke-virtual {v2, v3}, Landroid/net/NetworkCapabilities;->hasTransport(I)Z
                move-result v3
                if-eqz v3, :done_false
                const/4 v0, 0x1
                return v0
                :try_cm_end
                .catch Ljava/lang/Throwable; {:try_cm_start .. :try_cm_end} :done_false

                :done_false
                const/4 v0, 0x0
                return v0
            .end method

            .method public static checkAndEnforce(Landroid/content/Context;)V
                .locals 2
                if-nez p0, :have_ctx
                return-void
                :have_ctx
                sget-object v0, $monitorDesc->appContext:Landroid/content/Context;
                if-nez v0, :ctx_stored
                invoke-virtual {p0}, Landroid/content/Context;->getApplicationContext()Landroid/content/Context;
                move-result-object v0
                if-nez v0, :store_ctx
                move-object v0, p0
                :store_ctx
                sput-object v0, $monitorDesc->appContext:Landroid/content/Context;
                :ctx_stored
                invoke-static {p0}, $monitorDesc->isVpnActive(Landroid/content/Context;)Z
                move-result v0
                if-nez v0, :detected
                return-void
                :detected
                invoke-static {}, Landroid/os/Looper;->myLooper()Landroid/os/Looper;
                move-result-object v0
                invoke-static {}, Landroid/os/Looper;->getMainLooper()Landroid/os/Looper;
                move-result-object v1
                if-ne v0, v1, :post_main
                invoke-static {}, $monitorDesc->enforceOnMain()V
                return-void
                :post_main
                invoke-static {}, $monitorDesc->scheduleEnforce()V
                return-void
            .end method

            .method public static scheduleEnforce()V
                .locals 4
                sget-object v0, $monitorDesc->appContext:Landroid/content/Context;
                if-nez v0, :have_ctx
                return-void
                :have_ctx
                :try_post
                invoke-static {}, Landroid/os/Looper;->getMainLooper()Landroid/os/Looper;
                move-result-object v1
                new-instance v2, Landroid/os/Handler;
                invoke-direct {v2, v1}, Landroid/os/Handler;-><init>(Landroid/os/Looper;)V
                new-instance v3, $enforceTaskDesc
                invoke-direct {v3}, $enforceTaskDesc-><init>()V
                invoke-virtual {v2, v3}, Landroid/os/Handler;->post(Ljava/lang/Runnable;)Z
                :try_post_end
                .catch Ljava/lang/Throwable; {:try_post .. :try_post_end} :done
                :done
                return-void
            .end method

            .method public static enforceOnMain()V
                .locals 6
                sget-object v0, $monitorDesc->appContext:Landroid/content/Context;
                if-nez v0, :have_ctx
                return-void
                :have_ctx
                invoke-static {v0}, $monitorDesc->isVpnActive(Landroid/content/Context;)Z
                move-result v1
                if-nez v1, :vpn_found
                return-void
                :vpn_found
                :try_toast
                invoke-static {}, Ljava/lang/System;->currentTimeMillis()J
                move-result-wide v2
                sget-wide v4, $monitorDesc->lastWarnMs:J
                sub-long v4, v2, v4
                const-wide/16 v2, 0x7d0
                cmp-long v1, v4, v2
                if-gez v1, :do_toast
                const-wide/16 v2, 0x0
                cmp-long v1, v4, v2
                if-gez v1, :after_toast
                :do_toast
                invoke-static {}, Ljava/lang/System;->currentTimeMillis()J
                move-result-wide v2
                sput-wide v2, $monitorDesc->lastWarnMs:J
                const-string v1, "$escapedWarning"
                const/4 v2, 0x1
                invoke-static {v0, v1, v2}, Landroid/widget/Toast;->makeText(Landroid/content/Context;Ljava/lang/CharSequence;I)Landroid/widget/Toast;
                move-result-object v1
                invoke-virtual {v1}, Landroid/widget/Toast;->show()V
                :try_toast_end
                .catch Ljava/lang/Throwable; {:try_toast .. :try_toast_end} :after_toast
                :after_toast
                $blockSmaliBlock
                :done_enforce
                return-void
            .end method

            .method public static killIfStillActive()V
                .locals 2
                sget-object v0, $monitorDesc->appContext:Landroid/content/Context;
                if-eqz v0, :do_kill
                invoke-static {v0}, $monitorDesc->isVpnActive(Landroid/content/Context;)Z
                move-result v1
                if-nez v1, :do_kill
                return-void
                :do_kill
                invoke-static {}, Landroid/os/Process;->myPid()I
                move-result v1
                invoke-static {v1}, Landroid/os/Process;->killProcess(I)V
                return-void
            .end method
        """.trimIndent()

        val netCbSmali = """
            .class public final $netCbDesc
            .super Landroid/net/ConnectivityManager${'$'}NetworkCallback;

            .method public constructor <init>()V
                .locals 0
                invoke-direct {p0}, Landroid/net/ConnectivityManager${'$'}NetworkCallback;-><init>()V
                return-void
            .end method

            .method public onAvailable(Landroid/net/Network;)V
                .locals 0
                invoke-static {}, $monitorDesc->scheduleEnforce()V
                return-void
            .end method

            .method public onCapabilitiesChanged(Landroid/net/Network;Landroid/net/NetworkCapabilities;)V
                .locals 0
                invoke-static {}, $monitorDesc->scheduleEnforce()V
                return-void
            .end method

            .method public onLost(Landroid/net/Network;)V
                .locals 0
                return-void
            .end method
        """.trimIndent()

        val lifecycleSmali = """
            .class public final $lifecycleDesc
            .super Ljava/lang/Object;
            .implements Landroid/app/Application${'$'}ActivityLifecycleCallbacks;

            .method public constructor <init>()V
                .locals 0
                invoke-direct {p0}, Ljava/lang/Object;-><init>()V
                return-void
            .end method

            .method public onActivityCreated(Landroid/app/Activity;Landroid/os/Bundle;)V
                .locals 0
                return-void
            .end method

            .method public onActivityStarted(Landroid/app/Activity;)V
                .locals 0
                invoke-static {p1}, $monitorDesc->onActivityActive(Landroid/app/Activity;)V
                return-void
            .end method

            .method public onActivityResumed(Landroid/app/Activity;)V
                .locals 0
                invoke-static {p1}, $monitorDesc->onActivityActive(Landroid/app/Activity;)V
                return-void
            .end method

            .method public onActivityPaused(Landroid/app/Activity;)V
                .locals 0
                return-void
            .end method

            .method public onActivityStopped(Landroid/app/Activity;)V
                .locals 0
                return-void
            .end method

            .method public onActivitySaveInstanceState(Landroid/app/Activity;Landroid/os/Bundle;)V
                .locals 0
                return-void
            .end method

            .method public onActivityDestroyed(Landroid/app/Activity;)V
                .locals 0
                invoke-static {p1}, $monitorDesc->clearActivityIfMatch(Landroid/app/Activity;)V
                return-void
            .end method
        """.trimIndent()

        val enforceTaskSmali = """
            .class public final $enforceTaskDesc
            .super Ljava/lang/Object;
            .implements Ljava/lang/Runnable;

            .method public constructor <init>()V
                .locals 0
                invoke-direct {p0}, Ljava/lang/Object;-><init>()V
                return-void
            .end method

            .method public run()V
                .locals 0
                invoke-static {}, $monitorDesc->enforceOnMain()V
                return-void
            .end method
        """.trimIndent()

        val killTaskSmali = """
            .class public final $killTaskDesc
            .super Ljava/lang/Object;
            .implements Ljava/lang/Runnable;

            .method public constructor <init>()V
                .locals 0
                invoke-direct {p0}, Ljava/lang/Object;-><init>()V
                return-void
            .end method

            .method public run()V
                .locals 0
                invoke-static {}, $monitorDesc->killIfStillActive()V
                return-void
            .end method
        """.trimIndent()

        val dexBytes = assembleSmaliToDex(
            listOf(
                "ApkModifierVpnGuardProvider.smali" to providerSmali,
                "ApkModifierVpnMonitor.smali" to monitorSmali,
                "ApkModifierVpnNetCb.smali" to netCbSmali,
                "ApkModifierVpnLifecycle.smali" to lifecycleSmali,
                "ApkModifierVpnEnforceTask.smali" to enforceTaskSmali,
                "ApkModifierVpnKillTask.smali" to killTaskSmali
            ),
            workingDir,
            "vpn_guard"
        )
        val dexName = addSequentialDex(apkModule, dexBytes)
        return "Compiled real-time ConnectivityManager TRANSPORT_VPN + lifecycle monitor in $dexName ($providerDesc)"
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

    private fun injectCaptureGuardDialog(
        apkModule: ApkModule,
        workingDir: File,
        dialogTitle: String,
        dialogSubtitle: String,
        dialogHint: String,
        exitButtonLabel: String
    ): String {
        val table = BinaryResourceEditor.requireOrInitTableBlock(apkModule)
        val pkg = BinaryResourceEditor.pickMainPackage(table, apkModule.packageName)
        val layoutResId = pkg.resolveResourceId("layout", "dialog_protection")
        val appNameViewId = pkg.resolveResourceId("id", "protection_app_name")

        val layoutConstHex = if (layoutResId != 0) "0x${Integer.toHexString(layoutResId)}" else "0x0"
        val viewIdConstHex = if (appNameViewId != 0) "0x${Integer.toHexString(appNameViewId)}" else "0x0"

        val escapedTitle = escapeSmaliString(dialogTitle)
        val escapedSubtitle = escapeSmaliString(dialogSubtitle)
        val escapedHint = escapeSmaliString(dialogHint)
        val escapedExit = escapeSmaliString(exitButtonLabel)

        val captureTools = listOf(
            "com.guoshi.httpcanary" to "HttpCanary",
            "com.reqable.android" to "Reqable",
            "com.emanuelef.remote_capture" to "PCAPdroid",
            "com.minhui.networkcapture" to "NetCapture",
            "app.greyshirts.sslcapture" to "Packet Capture",
            "com.network.proxy" to "ProxyPin",
            "tech.httptoolkit.android.v1" to "HTTP Toolkit",
            "com.proxyman.proxymanandroid" to "Proxyman"
        )

        val detectChecksSmali = buildString {
            captureTools.forEachIndexed { idx, (pkgName, displayName) ->
                val nextLabel = if (idx == captureTools.lastIndex) ":ret_null" else ":check_${idx + 1}"
                append(
                    """
                    const-string v1, "$pkgName"
                    invoke-static {v0, v1}, $CAPTURE_GUARD_DESCRIPTOR->isPkgInstalled(Landroid/content/pm/PackageManager;Ljava/lang/String;)Z
                    move-result v1
                    if-eqz v1, $nextLabel
                    const-string v1, "${escapeSmaliString(displayName)}"
                    return-object v1
                    ${if (idx < captureTools.lastIndex) nextLabel else ""}
                    """.trimIndent()
                )
                append('\n')
            }
        }.trimEnd()

        val layoutBranchSmali = if (layoutResId != 0) {
            """
            const v1, $layoutConstHex
            invoke-virtual {p0}, Landroid/app/Activity;->getLayoutInflater()Landroid/view/LayoutInflater;
            move-result-object v2
            const/4 v3, 0x0
            invoke-virtual {v2, v1, v3}, Landroid/view/LayoutInflater;->inflate(ILandroid/view/ViewGroup;)Landroid/view/View;
            move-result-object v1
            if-eqz v1, :fallback_text
            ${if (appNameViewId != 0) {
                """
                const v2, $viewIdConstHex
                invoke-virtual {v1, v2}, Landroid/view/View;->findViewById(I)Landroid/view/View;
                move-result-object v2
                instance-of v3, v2, Landroid/widget/TextView;
                if-eqz v3, :skip_set_tv
                check-cast v2, Landroid/widget/TextView;
                invoke-virtual {v2, v0}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V
                :skip_set_tv
                """.trimIndent()
            } else ""}
            new-instance v2, Landroid/app/AlertDialog${'$'}Builder;
            invoke-direct {v2, p0}, Landroid/app/AlertDialog${'$'}Builder;-><init>(Landroid/content/Context;)V
            invoke-virtual {v2, v1}, Landroid/app/AlertDialog${'$'}Builder;->setView(Landroid/view/View;)Landroid/app/AlertDialog${'$'}Builder;
            move-result-object v2
            goto :configure_dialog
            """.trimIndent()
        } else {
            "goto :fallback_text"
        }

        val guardSmali = """
            .class public final $CAPTURE_GUARD_DESCRIPTOR
            .super Ljava/lang/Object;

            .field private static lcInstalled:Z
            .field private static shownActivity:Ljava/lang/ref/WeakReference;

            .method public constructor <init>()V
                .locals 0
                invoke-direct {p0}, Ljava/lang/Object;-><init>()V
                return-void
            .end method

            .method private static isPkgInstalled(Landroid/content/pm/PackageManager;Ljava/lang/String;)Z
                .locals 1
                const/4 v0, 0x0
                :try_pkg
                invoke-virtual {p0, p1, v0}, Landroid/content/pm/PackageManager;->getApplicationInfo(Ljava/lang/String;I)Landroid/content/pm/ApplicationInfo;
                const/4 v0, 0x1
                return v0
                :try_pkg_end
                .catch Ljava/lang/Throwable; {:try_pkg .. :try_pkg_end} :not_found
                :not_found
                const/4 v0, 0x0
                return v0
            .end method

            .method private static detectCaptureTool(Landroid/content/Context;)Ljava/lang/String;
                .locals 2
                :try_pm
                invoke-virtual {p0}, Landroid/content/Context;->getPackageManager()Landroid/content/pm/PackageManager;
                move-result-object v0
                if-nez v0, :pm_ready
                goto :ret_null
                :pm_ready
                $detectChecksSmali
                :ret_null
                const/4 v0, 0x0
                return-object v0
                :try_pm_end
                .catch Ljava/lang/Throwable; {:try_pm .. :try_pm_end} :err_null
                :err_null
                const/4 v0, 0x0
                return-object v0
            .end method

            .method private static installLifecycle(Landroid/app/Activity;)V
                .locals 2
                sget-boolean v0, $CAPTURE_GUARD_DESCRIPTOR->lcInstalled:Z
                if-eqz v0, :do_lc
                return-void
                :do_lc
                const/4 v0, 0x1
                sput-boolean v0, $CAPTURE_GUARD_DESCRIPTOR->lcInstalled:Z
                :try_lc
                invoke-virtual {p0}, Landroid/app/Activity;->getApplication()Landroid/app/Application;
                move-result-object v0
                if-eqz v0, :done_lc
                new-instance v1, $CAPTURE_LC_DESCRIPTOR
                invoke-direct {v1}, $CAPTURE_LC_DESCRIPTOR-><init>()V
                invoke-virtual {v0, v1}, Landroid/app/Application;->registerActivityLifecycleCallbacks(Landroid/app/Application${'$'}ActivityLifecycleCallbacks;)V
                :try_lc_end
                .catch Ljava/lang/Throwable; {:try_lc .. :try_lc_end} :done_lc
                :done_lc
                return-void
            .end method

            .method public static checkAndShow(Landroid/app/Activity;)Z
                .locals 4
                const/4 v0, 0x0
                if-nez p0, :act_ok
                return v0
                :act_ok
                invoke-virtual {p0}, Landroid/app/Activity;->isFinishing()Z
                move-result v1
                if-eqz v1, :not_finishing
                return v0
                :not_finishing
                invoke-static {p0}, $CAPTURE_GUARD_DESCRIPTOR->installLifecycle(Landroid/app/Activity;)V
                invoke-static {p0}, $CAPTURE_GUARD_DESCRIPTOR->detectCaptureTool(Landroid/content/Context;)Ljava/lang/String;
                move-result-object v0
                if-nez v0, :tool_found
                const/4 v1, 0x0
                return v1
                :tool_found
                sget-object v1, $CAPTURE_GUARD_DESCRIPTOR->shownActivity:Ljava/lang/ref/WeakReference;
                if-eqz v1, :not_shown
                invoke-virtual {v1}, Ljava/lang/ref/WeakReference;->get()Ljava/lang/Object;
                move-result-object v1
                if-ne v1, p0, :not_shown
                const/4 v1, 0x1
                return v1
                :not_shown
                new-instance v1, Ljava/lang/ref/WeakReference;
                invoke-direct {v1, p0}, Ljava/lang/ref/WeakReference;-><init>(Ljava/lang/Object;)V
                sput-object v1, $CAPTURE_GUARD_DESCRIPTOR->shownActivity:Ljava/lang/ref/WeakReference;

                :try_inflate
                $layoutBranchSmali
                :try_inflate_end
                .catch Ljava/lang/Throwable; {:try_inflate .. :try_inflate_end} :fallback_text

                :fallback_text
                new-instance v2, Landroid/app/AlertDialog${'$'}Builder;
                invoke-direct {v2, p0}, Landroid/app/AlertDialog${'$'}Builder;-><init>(Landroid/content/Context;)V
                const-string v1, "$escapedTitle"
                invoke-virtual {v2, v1}, Landroid/app/AlertDialog${'$'}Builder;->setTitle(Ljava/lang/CharSequence;)Landroid/app/AlertDialog${'$'}Builder;
                move-result-object v2
                new-instance v1, Ljava/lang/StringBuilder;
                invoke-direct {v1}, Ljava/lang/StringBuilder;-><init>()V
                const-string v3, "$escapedSubtitle "
                invoke-virtual {v1, v3}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;
                invoke-virtual {v1, v0}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;
                const-string v3, "\n$escapedHint"
                invoke-virtual {v1, v3}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;
                invoke-virtual {v1}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;
                move-result-object v1
                invoke-virtual {v2, v1}, Landroid/app/AlertDialog${'$'}Builder;->setMessage(Ljava/lang/CharSequence;)Landroid/app/AlertDialog${'$'}Builder;
                move-result-object v2

                :configure_dialog
                :try_show
                const/4 v1, 0x0
                invoke-virtual {v2, v1}, Landroid/app/AlertDialog${'$'}Builder;->setCancelable(Z)Landroid/app/AlertDialog${'$'}Builder;
                move-result-object v2
                const-string v1, "$escapedExit"
                new-instance v3, $CAPTURE_EXIT_DESCRIPTOR
                invoke-direct {v3, p0}, $CAPTURE_EXIT_DESCRIPTOR-><init>(Landroid/app/Activity;)V
                invoke-virtual {v2, v1, v3}, Landroid/app/AlertDialog${'$'}Builder;->setPositiveButton(Ljava/lang/CharSequence;Landroid/content/DialogInterface${'$'}OnClickListener;)Landroid/app/AlertDialog${'$'}Builder;
                move-result-object v2
                invoke-virtual {v2}, Landroid/app/AlertDialog${'$'}Builder;->show()Landroid/app/AlertDialog;
                :try_show_end
                .catch Ljava/lang/Throwable; {:try_show .. :try_show_end} :show_done
                :show_done
                const/4 v0, 0x1
                return v0
            .end method

            .method public static checkAndShowVoid(Landroid/app/Activity;)V
                .locals 0
                invoke-static {p0}, $CAPTURE_GUARD_DESCRIPTOR->checkAndShow(Landroid/app/Activity;)Z
                return-void
            .end method
        """.trimIndent()

        val exitListenerSmali = """
            .class public final $CAPTURE_EXIT_DESCRIPTOR
            .super Ljava/lang/Object;
            .implements Landroid/content/DialogInterface${'$'}OnClickListener;

            .field private final activity:Landroid/app/Activity;

            .method public constructor <init>(Landroid/app/Activity;)V
                .locals 0
                invoke-direct {p0}, Ljava/lang/Object;-><init>()V
                iput-object p1, p0, $CAPTURE_EXIT_DESCRIPTOR->activity:Landroid/app/Activity;
                return-void
            .end method

            .method public onClick(Landroid/content/DialogInterface;I)V
                .locals 1
                :try_exit
                iget-object v0, p0, $CAPTURE_EXIT_DESCRIPTOR->activity:Landroid/app/Activity;
                if-eqz v0, :kill
                invoke-virtual {v0}, Landroid/app/Activity;->finishAffinity()V
                :kill
                invoke-static {}, Landroid/os/Process;->myPid()I
                move-result v0
                invoke-static {v0}, Landroid/os/Process;->killProcess(I)V
                :try_exit_end
                .catch Ljava/lang/Throwable; {:try_exit .. :try_exit_end} :done
                :done
                return-void
            .end method
        """.trimIndent()

        val lifecycleSmali = """
            .class public final $CAPTURE_LC_DESCRIPTOR
            .super Ljava/lang/Object;
            .implements Landroid/app/Application${'$'}ActivityLifecycleCallbacks;

            .method public constructor <init>()V
                .locals 0
                invoke-direct {p0}, Ljava/lang/Object;-><init>()V
                return-void
            .end method

            .method public onActivityCreated(Landroid/app/Activity;Landroid/os/Bundle;)V
                .locals 0
                return-void
            .end method

            .method public onActivityStarted(Landroid/app/Activity;)V
                .locals 0
                return-void
            .end method

            .method public onActivityResumed(Landroid/app/Activity;)V
                .locals 0
                invoke-static {p1}, $CAPTURE_GUARD_DESCRIPTOR->checkAndShow(Landroid/app/Activity;)Z
                return-void
            .end method

            .method public onActivityPaused(Landroid/app/Activity;)V
                .locals 0
                return-void
            .end method

            .method public onActivityStopped(Landroid/app/Activity;)V
                .locals 0
                return-void
            .end method

            .method public onActivitySaveInstanceState(Landroid/app/Activity;Landroid/os/Bundle;)V
                .locals 0
                return-void
            .end method

            .method public onActivityDestroyed(Landroid/app/Activity;)V
                .locals 0
                return-void
            .end method
        """.trimIndent()

        val dexSources = apkModule.listDexFiles()
        var hookedTargetSummary: String? = null
        val empezarPattern = Regex("^L(?:.*/)?empezar;$")

        // Priority 1: AppCreator 24 dynamic */empezar.preiniciar_3()V hook (preserves all original code)
        for (dexSrc in dexSources) {
            val dexBytes = dexSrc.openStream().use { it.readBytes() }
            val tmpIn = File(workingDir, "cap_empezar_${dexSrc.dexNumber}.dex").apply { writeBytes(dexBytes) }
            val dexFile = DexFileFactory.loadDexFile(tmpIn, Opcodes.forApi(DEFAULT_API_LEVEL))
            val targetClass = dexFile.classes.firstOrNull { empezarPattern.matches(it.type) } ?: continue
            val preiniciar = targetClass.methods.firstOrNull { m ->
                m.name == "preiniciar_3" &&
                    m.parameterTypes.isEmpty() &&
                    m.returnType == "V" &&
                    m.implementation != null
            } ?: continue

            val rewritten = rewriteMethodWithGuardEntry(dexFile, targetClass.type, preiniciar)
            val tmpOut = File(workingDir, "cap_empezar_out_${dexSrc.dexNumber}.dex")
            DexPool.writeTo(tmpOut.absolutePath, rewritten)
            replaceDexBytes(apkModule, dexSrc.alias, tmpOut.readBytes())
            hookedTargetSummary = "${targetClass.type}->preiniciar_3()"
            break
        }

        // Priority 2 Fallback: Hook Launcher Activity onCreate(Bundle) before return-void
        if (hookedTargetSummary == null) {
            val manifest = apkModule.androidManifest
            val mainActDesc = manifest?.mainActivityClassName
                ?.let { manifest.fullClassName(it) }
                ?.let(::toDexDescriptor)
            if (mainActDesc != null) {
                for (dexSrc in dexSources) {
                    val dexBytes = dexSrc.openStream().use { it.readBytes() }
                    val tmpIn = File(workingDir, "cap_main_${dexSrc.dexNumber}.dex").apply { writeBytes(dexBytes) }
                    val dexFile = DexFileFactory.loadDexFile(tmpIn, Opcodes.forApi(DEFAULT_API_LEVEL))
                    val targetClass = dexFile.classes.firstOrNull { it.type == mainActDesc } ?: continue
                    val onCreate = targetClass.methods.firstOrNull { m ->
                        m.name == "onCreate" &&
                            m.implementation != null &&
                            m.parameterTypes.size == 1 &&
                            m.parameterTypes[0].toString() == "Landroid/os/Bundle;"
                    } ?: continue

                    val rewritten = rewriteActivityReturnWithVoidGuard(
                        dexFile,
                        targetClass.type,
                        onCreate,
                        ImmutableMethodReference(
                            CAPTURE_GUARD_DESCRIPTOR,
                            "checkAndShowVoid",
                            listOf("Landroid/app/Activity;"),
                            "V"
                        )
                    )
                    val tmpOut = File(workingDir, "cap_main_out_${dexSrc.dexNumber}.dex")
                    DexPool.writeTo(tmpOut.absolutePath, rewritten)
                    replaceDexBytes(apkModule, dexSrc.alias, tmpOut.readBytes())
                    hookedTargetSummary = "${targetClass.type}->onCreate()"
                    break
                }
            }
        }

        val helperDexBytes = assembleSmaliToDex(
            listOf(
                "ApkModifierCaptureGuard.smali" to guardSmali,
                "ApkModifierCaptureExitListener.smali" to exitListenerSmali,
                "ApkModifierCaptureLifecycle.smali" to lifecycleSmali
            ),
            workingDir,
            "capture_guard"
        )
        val addedDexName = addSequentialDex(apkModule, helperDexBytes)

        return "Compiled CaptureGuard ($addedDexName, layout=$layoutConstHex, view=$viewIdConstHex) hooked ${hookedTargetSummary ?: "helper-only"}"
    }

    private fun rewriteMethodWithGuardEntry(
        dexFile: DexFile,
        targetClassDesc: String,
        targetMethod: Method
    ): DexFile {
        val guardBoolRef = ImmutableMethodReference(
            CAPTURE_GUARD_DESCRIPTOR,
            "checkAndShow",
            listOf("Landroid/app/Activity;"),
            "Z"
        )
        val guardVoidRef = ImmutableMethodReference(
            CAPTURE_GUARD_DESCRIPTOR,
            "checkAndShowVoid",
            listOf("Landroid/app/Activity;"),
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
                        if (mutable.instructions.isEmpty()) return super.rewrite(method)

                        val paramRegs = MethodUtil.getParameterRegisterCount(method)
                        val p0Register = (mutable.registerCount - paramRegs).coerceAtLeast(0)

                        if (p0Register >= 1) {
                            val origStartLabel = mutable.newLabelForIndex(0)
                            val callCheck = if (p0Register <= 15) {
                                BuilderInstruction35c(
                                    Opcode.INVOKE_STATIC,
                                    1,
                                    p0Register,
                                    0,
                                    0,
                                    0,
                                    0,
                                    guardBoolRef
                                )
                            } else {
                                BuilderInstruction3rc(
                                    Opcode.INVOKE_STATIC_RANGE,
                                    p0Register,
                                    1,
                                    guardBoolRef
                                )
                            }
                            mutable.addInstruction(0, callCheck)
                            mutable.addInstruction(1, BuilderInstruction11x(Opcode.MOVE_RESULT, 0))
                            mutable.addInstruction(2, BuilderInstruction21t(Opcode.IF_EQZ, 0, origStartLabel))
                            mutable.addInstruction(3, BuilderInstruction10x(Opcode.RETURN_VOID))
                        } else {
                            val callVoid = if (p0Register <= 15) {
                                BuilderInstruction35c(
                                    Opcode.INVOKE_STATIC,
                                    1,
                                    p0Register,
                                    0,
                                    0,
                                    0,
                                    0,
                                    guardVoidRef
                                )
                            } else {
                                BuilderInstruction3rc(
                                    Opcode.INVOKE_STATIC_RANGE,
                                    p0Register,
                                    1,
                                    guardVoidRef
                                )
                            }
                            mutable.addInstruction(0, callVoid)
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

    private fun rewriteActivityReturnWithVoidGuard(
        dexFile: DexFile,
        targetClassDesc: String,
        targetMethod: Method,
        hookMethodRef: ImmutableMethodReference
    ): DexFile {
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

package com.apkmodifier.app.core.di

import android.content.Context
import com.apkmodifier.app.BuildConfig
import com.apkmodifier.app.core.network.NetworkMonitor
import com.apkmodifier.app.core.security.SafeFileHandler
import com.apkmodifier.app.core.updater.AppUpdateManager
import com.apkmodifier.app.data.local.db.ApkModifierDatabase
import com.apkmodifier.app.data.local.prefs.UserPreferencesRepository
import com.apkmodifier.app.data.remote.NetworkClientFactory
import com.apkmodifier.app.data.repository.ApkRepository
import com.apkmodifier.app.data.repository.ModificationRepository
import com.apkmodifier.app.data.repository.ProcessingRepository
import com.apkmodifier.app.engine.impl.AndroidApkAnalyzer
import com.apkmodifier.app.engine.impl.DefaultCompatibilityChecker
import com.apkmodifier.app.engine.impl.MockPatchEngine
import com.apkmodifier.app.engine.impl.patcher.ApkSigningService
import com.apkmodifier.app.engine.impl.patcher.RealPatchEngine
import com.apkmodifier.app.engine.interfaces.ApkAnalyzer
import com.apkmodifier.app.engine.interfaces.CompatibilityChecker
import com.apkmodifier.app.engine.interfaces.PatchEngine

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val safeFileHandler: SafeFileHandler by lazy { SafeFileHandler(appContext) }
    val networkMonitor: NetworkMonitor by lazy { NetworkMonitor(appContext) }
    val userPreferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(appContext)
    }

    val database: ApkModifierDatabase by lazy { ApkModifierDatabase.build(appContext) }

    val apkAnalyzer: ApkAnalyzer by lazy { AndroidApkAnalyzer(appContext) }
    val compatibilityChecker: CompatibilityChecker by lazy { DefaultCompatibilityChecker() }
    val signingService: ApkSigningService by lazy {
        ApkSigningService(safeFileHandler.workbenchKeystoreFile)
    }
    val patchEngine: PatchEngine by lazy {
        if (BuildConfig.ENGINE_REAL_PATCHING_ENABLED) {
            RealPatchEngine(
                exportsDirectory = safeFileHandler.exportsDir,
                signingService = signingService,
                compatibilityChecker = compatibilityChecker
            )
        } else {
            MockPatchEngine(compatibilityChecker)
        }
    }

    val okHttpClient by lazy { NetworkClientFactory.createOkHttpClient() }

    val appUpdateManager: AppUpdateManager by lazy {
        AppUpdateManager(
            context = appContext,
            prefsRepository = userPreferencesRepository,
            networkMonitor = networkMonitor,
            safeFileHandler = safeFileHandler,
            okHttpClient = okHttpClient
        )
    }

    val apkRepository: ApkRepository by lazy {
        ApkRepository(
            recentApkDao = database.recentApkDao(),
            prefsRepository = userPreferencesRepository,
            safeFileHandler = safeFileHandler,
            apkAnalyzer = apkAnalyzer
        )
    }

    val modificationRepository: ModificationRepository by lazy {
        ModificationRepository(
            dao = database.cachedModificationDao(),
            prefsRepository = userPreferencesRepository,
            networkMonitor = networkMonitor,
            safeFileHandler = safeFileHandler,
            okHttpClient = okHttpClient
        )
    }

    val processingRepository: ProcessingRepository by lazy {
        ProcessingRepository(
            historyDao = database.processingHistoryDao(),
            patchEngine = patchEngine,
            safeFileHandler = safeFileHandler
        )
    }
}

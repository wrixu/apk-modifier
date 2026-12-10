package com.apkmodifier.app.core.di

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.apkmodifier.app.ui.screens.analysis.ApkAnalysisViewModel
import com.apkmodifier.app.ui.screens.details.ModificationDetailsViewModel
import com.apkmodifier.app.ui.screens.home.HomeViewModel
import com.apkmodifier.app.ui.screens.library.LibraryViewModel
import com.apkmodifier.app.ui.screens.processing.ProcessingViewModel
import com.apkmodifier.app.ui.screens.results.ResultsViewModel
import com.apkmodifier.app.ui.screens.settings.SettingsViewModel

class AppViewModelFactory(
    private val container: AppContainer
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(HomeViewModel::class.java) -> HomeViewModel(
                apkRepository = container.apkRepository,
                modificationRepository = container.modificationRepository,
                prefsRepository = container.userPreferencesRepository,
                networkMonitor = container.networkMonitor,
                compatibilityChecker = container.compatibilityChecker,
                appUpdateManager = container.appUpdateManager
            ) as T

            modelClass.isAssignableFrom(LibraryViewModel::class.java) -> LibraryViewModel(
                modificationRepository = container.modificationRepository,
                apkRepository = container.apkRepository,
                prefsRepository = container.userPreferencesRepository,
                networkMonitor = container.networkMonitor,
                compatibilityChecker = container.compatibilityChecker
            ) as T

            modelClass.isAssignableFrom(ModificationDetailsViewModel::class.java) -> ModificationDetailsViewModel(
                modificationRepository = container.modificationRepository,
                apkRepository = container.apkRepository,
                processingRepository = container.processingRepository,
                safeFileHandler = container.safeFileHandler,
                compatibilityChecker = container.compatibilityChecker
            ) as T

            modelClass.isAssignableFrom(ApkAnalysisViewModel::class.java) -> ApkAnalysisViewModel(
                apkRepository = container.apkRepository
            ) as T

            modelClass.isAssignableFrom(ProcessingViewModel::class.java) -> ProcessingViewModel(
                modificationRepository = container.modificationRepository,
                apkRepository = container.apkRepository,
                processingRepository = container.processingRepository
            ) as T

            modelClass.isAssignableFrom(ResultsViewModel::class.java) -> ResultsViewModel(
                processingRepository = container.processingRepository,
                safeFileHandler = container.safeFileHandler
            ) as T

            modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(
                prefsRepository = container.userPreferencesRepository,
                modificationRepository = container.modificationRepository,
                apkRepository = container.apkRepository,
                safeFileHandler = container.safeFileHandler,
                networkMonitor = container.networkMonitor,
                appUpdateManager = container.appUpdateManager
            ) as T

            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}

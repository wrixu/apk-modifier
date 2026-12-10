package com.apkmodifier.app

import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apkmodifier.app.core.di.AppViewModelFactory
import com.apkmodifier.app.core.localization.AppLanguage
import com.apkmodifier.app.core.localization.LocaleManager
import com.apkmodifier.app.data.local.prefs.AppThemeMode
import com.apkmodifier.app.ui.navigation.ApkModifierNavHost
import com.apkmodifier.app.ui.theme.ApkModifierTheme
import kotlinx.coroutines.flow.first

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        val appContainer = (application as ApkModifierApplication).container
        val viewModelFactory = AppViewModelFactory(appContainer)

        setContent {
            val loadedPrefs by appContainer.userPreferencesRepository.preferencesFlow
                .collectAsStateWithLifecycle(initialValue = null)

            // Reconcile stored preference once without fighting initialValue emissions
            LaunchedEffect(Unit) {
                val savedPrefs = appContainer.userPreferencesRepository.preferencesFlow.first()
                if (LocaleManager.hasExplicitLocale()) {
                    val activeLocale = LocaleManager.currentAppLanguage()
                    if (activeLocale != savedPrefs.language) {
                        appContainer.userPreferencesRepository.setLanguage(activeLocale)
                    }
                } else if (savedPrefs.language != AppLanguage.ENGLISH) {
                    LocaleManager.applyLanguage(savedPrefs.language)
                }
            }

            val effectiveTheme = loadedPrefs?.themeMode ?: AppThemeMode.DARK
            val systemDark = isSystemInDarkTheme()
            val isDark = when (effectiveTheme) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> systemDark
            }

            LaunchedEffect(isDark) {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }

            val activeLanguage = if (LocaleManager.hasExplicitLocale()) {
                LocaleManager.currentAppLanguage()
            } else {
                loadedPrefs?.language ?: AppLanguage.ENGLISH
            }

            CompositionLocalProvider(LocalLayoutDirection provides activeLanguage.layoutDirection) {
                ApkModifierTheme(themeMode = effectiveTheme) {
                    if (loadedPrefs != null) {
                        ApkModifierNavHost(viewModelFactory = viewModelFactory)
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                        )
                    }
                }
            }
        }
    }
}

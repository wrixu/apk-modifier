package com.apkmodifier.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apkmodifier.app.core.di.AppViewModelFactory
import com.apkmodifier.app.core.localization.LocaleManager
import com.apkmodifier.app.data.local.prefs.UserPreferences
import com.apkmodifier.app.ui.navigation.ApkModifierNavHost
import com.apkmodifier.app.ui.theme.ApkModifierTheme

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContainer = (application as ApkModifierApplication).container
        val viewModelFactory = AppViewModelFactory(appContainer)

        setContent {
            val prefs by appContainer.userPreferencesRepository.preferencesFlow
                .collectAsStateWithLifecycle(initialValue = UserPreferences())

            LaunchedEffect(prefs.language) {
                val active = LocaleManager.currentAppLanguage()
                if (active != prefs.language) {
                    LocaleManager.applyLanguage(prefs.language)
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides prefs.language.layoutDirection) {
                ApkModifierTheme(themeMode = prefs.themeMode) {
                    ApkModifierNavHost(viewModelFactory = viewModelFactory)
                }
            }
        }
    }
}

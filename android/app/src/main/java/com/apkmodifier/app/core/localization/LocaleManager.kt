package com.apkmodifier.app.core.localization

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.os.LocaleListCompat

enum class AppLanguage(
    val tag: String,
    val isRtl: Boolean
) {
    ENGLISH("en", false),
    ARABIC("ar", true),
    FRENCH("fr", false);

    val layoutDirection: LayoutDirection
        get() = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    companion object {
        fun fromTag(tag: String?): AppLanguage {
            val normalized = tag?.lowercase()?.substringBefore('-')
            return entries.firstOrNull { it.tag == normalized } ?: ENGLISH
        }
    }
}

object LocaleManager {
    fun applyLanguage(language: AppLanguage) {
        val locales = LocaleListCompat.forLanguageTags(language.tag)
        if (AppCompatDelegate.getApplicationLocales() != locales) {
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }

    fun hasExplicitLocale(): Boolean {
        return !AppCompatDelegate.getApplicationLocales().isEmpty
    }

    fun currentAppLanguage(): AppLanguage {
        val currentTags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        val first = currentTags.split(',').firstOrNull()?.takeIf { it.isNotBlank() }
        return AppLanguage.fromTag(first)
    }
}

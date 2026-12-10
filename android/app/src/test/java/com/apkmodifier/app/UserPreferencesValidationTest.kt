package com.apkmodifier.app

import androidx.compose.ui.unit.LayoutDirection
import com.apkmodifier.app.core.localization.AppLanguage
import com.apkmodifier.app.data.local.prefs.UserPreferencesRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserPreferencesValidationTest {

    @Test
    fun `enforces https only API base URLs and normalizes trailing slash`() {
        assertTrue(UserPreferencesRepository.isValidHttpsUrl("https://apk-modifier-api.vercel.app/"))
        assertFalse(UserPreferencesRepository.isValidHttpsUrl("http://apk-modifier-api.vercel.app/"))
        assertFalse(UserPreferencesRepository.isValidHttpsUrl("ftp://example.com"))
        assertFalse(UserPreferencesRepository.isValidHttpsUrl("https://bad url.com"))
        assertEquals(
            "https://example.com/api/",
            UserPreferencesRepository.normalizeUrl("  https://example.com/api  ")
        )
    }

    @Test
    fun `resolves AppLanguage tags and RTL direction properly`() {
        assertEquals(AppLanguage.ARABIC, AppLanguage.fromTag("ar"))
        assertEquals(AppLanguage.ARABIC, AppLanguage.fromTag("ar-DZ"))
        assertTrue(AppLanguage.ARABIC.isRtl)
        assertEquals(LayoutDirection.Rtl, AppLanguage.ARABIC.layoutDirection)

        assertEquals(AppLanguage.FRENCH, AppLanguage.fromTag("fr-FR"))
        assertFalse(AppLanguage.FRENCH.isRtl)
        assertEquals(LayoutDirection.Ltr, AppLanguage.FRENCH.layoutDirection)

        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag(null))
    }
}

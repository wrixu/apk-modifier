package com.apkmodifier.app

import com.apkmodifier.app.core.security.SafeFileHandler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SafeFileHandlerTest {

    @Test
    fun `sanitizes unsafe apk file names against path traversal`() {
        val cleaned = SafeFileHandler.sanitizeApkFileName("../../etc/evil:app.apk")
        assertFalse(cleaned.contains(".."))
        assertFalse(cleaned.contains("/"))
        assertFalse(cleaned.contains(":"))
        assertEquals("evil_app.apk", cleaned)

        val fallback = SafeFileHandler.sanitizeApkFileName("///")
        assertEquals("artifact.apk", fallback)
    }
}

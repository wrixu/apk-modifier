package com.apkmodifier.app.ui.navigation

import android.net.Uri

sealed class Screen(val route: String) {
    data object Home : Screen("home")
    data object Library : Screen("library?compatibleOnly={compatibleOnly}") {
        fun createRoute(compatibleOnly: Boolean = false): String =
            "library?compatibleOnly=$compatibleOnly"
    }
    data object Results : Screen("results?runId={runId}") {
        fun createRoute(runId: String? = null): String =
            if (runId.isNullOrBlank()) "results" else "results?runId=${Uri.encode(runId)}"
    }
    data object Settings : Screen("settings")
    data object ApkAnalysis : Screen("analysis")
    data object ModificationDetails : Screen("details/{modificationId}") {
        fun createRoute(modificationId: String): String =
            "details/${Uri.encode(modificationId)}"
    }
    data object Processing : Screen("processing/{modificationId}") {
        fun createRoute(modificationId: String): String =
            "processing/${Uri.encode(modificationId)}"
    }
}

package com.apkmodifier.app.engine.model

import kotlinx.serialization.Serializable

@Serializable
enum class CompatibilityStatus {
    COMPATIBLE,
    PARTIALLY_COMPATIBLE,
    INCOMPATIBLE,
    UNKNOWN
}

@Serializable
data class CompatibilityCheckItem(
    val ruleName: String,
    val passed: Boolean,
    val detail: String,
    val isBlocking: Boolean = true
)

@Serializable
data class CompatibilityReport(
    val status: CompatibilityStatus,
    val checks: List<CompatibilityCheckItem>,
    val summaryReason: String
)

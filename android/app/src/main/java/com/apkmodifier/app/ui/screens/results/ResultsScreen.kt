package com.apkmodifier.app.ui.screens.results

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apkmodifier.app.R
import com.apkmodifier.app.core.util.Formatters
import com.apkmodifier.app.engine.model.PatchExecutionResult
import com.apkmodifier.app.ui.components.EmptyStateCard
import com.apkmodifier.app.ui.components.MonospaceInfoRow
import com.apkmodifier.app.ui.components.SectionHeader
import com.apkmodifier.app.ui.components.StatusPill
import com.apkmodifier.app.ui.components.WorkbenchCard
import com.apkmodifier.app.ui.components.WorkbenchTopBar
import com.apkmodifier.app.ui.theme.LocalExtendedColors
import com.apkmodifier.app.ui.theme.MonoBadgeStyle

@Composable
fun ResultsScreen(
    viewModel: ResultsViewModel,
    initialRunId: String?
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val ext = LocalExtendedColors.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(initialRunId) {
        viewModel.selectRun(initialRunId)
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val reportSavedMsg = stringResource(R.string.results_report_saved)
    val apkSavedMsg = stringResource(R.string.results_apk_saved)
    val noAppMsg = stringResource(R.string.results_no_app_for_intent)

    val exportReportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        val current = state.selectedResult
        if (uri != null && current != null) {
            viewModel.exportSimulationReportToUri(uri, current, reportSavedMsg)
        }
    }

    val exportApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { uri: Uri? ->
        val current = state.selectedResult as? PatchExecutionResult.Success
        if (uri != null && current != null) {
            viewModel.exportOutputApkToUri(uri, current, apkSavedMsg)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            WorkbenchTopBar(title = stringResource(R.string.results_title))
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val active = state.selectedResult
            if (active == null) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.History,
                        title = stringResource(R.string.results_title),
                        body = stringResource(R.string.results_history_empty)
                    )
                }
            } else {
                item {
                    ResultSummaryCard(
                        result = active,
                        onExportReport = {
                            exportReportLauncher.launch("apk_modifier_report_${active.runId.take(8)}.json")
                        },
                        onShareReport = {
                            val uri = viewModel.createShareableReportUri(context, active)
                            if (uri != null) {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/json"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(intent, null))
                                }.onFailure { viewModel.notifyMessage(noAppMsg) }
                            }
                        },
                        onExportApk = { successResult ->
                            exportApkLauncher.launch(successResult.outputFileName)
                        },
                        onShareApk = { successResult ->
                            val uri = viewModel.createShareableApkUri(context, successResult)
                            if (uri != null) {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/vnd.android.package-archive"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(intent, null))
                                }.onFailure { viewModel.notifyMessage(noAppMsg) }
                            }
                        },
                        onInstallApk = { successResult ->
                            val uri = viewModel.createShareableApkUri(context, successResult)
                            if (uri != null) {
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, "application/vnd.android.package-archive")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                runCatching {
                                    context.startActivity(intent)
                                }.onFailure { viewModel.notifyMessage(noAppMsg) }
                            }
                        }
                    )
                }

                if (state.history.size > 1) {
                    item {
                        SectionHeader(title = stringResource(R.string.results_history_title))
                    }
                    items(state.history, key = { it.runId }) { entry ->
                        val isSelected = entry.runId == active.runId
                        WorkbenchCard(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { viewModel.selectRun(entry.runId) },
                            borderColor = if (isSelected) MaterialTheme.colorScheme.primary else ext.border
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.modificationTitle,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = entry.sourcePackageName ?: entry.sourceFileName,
                                        style = MonoBadgeStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = Formatters.formatTimestamp(entry.finishedAtEpochMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.textMuted
                                    )
                                }
                                ResultStatusChip(entry)
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun ResultStatusChip(result: PatchExecutionResult) {
    val ext = LocalExtendedColors.current
    when (result) {
        is PatchExecutionResult.MockSimulated -> StatusPill(
            text = "SIMULATED",
            containerColor = ext.warningContainer,
            contentColor = ext.warning,
            isMonospace = true
        )
        is PatchExecutionResult.Success -> StatusPill(
            text = "PATCHED",
            containerColor = ext.successContainer,
            contentColor = ext.success,
            isMonospace = true
        )
        is PatchExecutionResult.Failed -> StatusPill(
            text = "FAILED",
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.error,
            isMonospace = true
        )
        is PatchExecutionResult.Cancelled -> StatusPill(
            text = "CANCELLED",
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            isMonospace = true
        )
    }
}

@Composable
private fun ResultSummaryCard(
    result: PatchExecutionResult,
    onExportReport: () -> Unit,
    onShareReport: () -> Unit,
    onExportApk: (PatchExecutionResult.Success) -> Unit,
    onShareApk: (PatchExecutionResult.Success) -> Unit,
    onInstallApk: (PatchExecutionResult.Success) -> Unit
) {
    val ext = LocalExtendedColors.current

    val (headerTitle, headerIcon, headerColor) = when (result) {
        is PatchExecutionResult.MockSimulated -> Triple(
            stringResource(R.string.results_status_simulated),
            Icons.Outlined.Science,
            ext.warning
        )
        is PatchExecutionResult.Success -> Triple(
            stringResource(R.string.results_status_success),
            Icons.Outlined.CheckCircle,
            ext.success
        )
        is PatchExecutionResult.Failed -> Triple(
            stringResource(R.string.results_status_failed),
            Icons.Outlined.ErrorOutline,
            MaterialTheme.colorScheme.error
        )
        is PatchExecutionResult.Cancelled -> Triple(
            stringResource(R.string.results_status_cancelled),
            Icons.Outlined.ErrorOutline,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    WorkbenchCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = headerColor.copy(alpha = 0.5f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(imageVector = headerIcon, contentDescription = null, tint = headerColor)
            Text(
                text = headerTitle,
                style = MaterialTheme.typography.titleMedium,
                color = headerColor
            )
        }

        if (result is PatchExecutionResult.MockSimulated) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.results_simulated_notice),
                style = MaterialTheme.typography.bodySmall,
                color = ext.onWarningContainer
            )
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = ext.border)
        Spacer(Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.results_output_info),
            style = MaterialTheme.typography.titleSmall
        )
        Spacer(Modifier.height(4.dp))

        MonospaceInfoRow(
            label = stringResource(R.string.results_field_source_apk),
            value = "${result.sourceFileName} (${result.sourcePackageName ?: "n/a"})"
        )
        MonospaceInfoRow(
            label = stringResource(R.string.results_field_modification),
            value = result.modificationTitle
        )
        MonospaceInfoRow(
            label = stringResource(R.string.results_field_duration),
            value = Formatters.formatDuration((result.finishedAtEpochMs - result.startedAtEpochMs).coerceAtLeast(0L))
        )

        when (result) {
            is PatchExecutionResult.MockSimulated -> {
                MonospaceInfoRow(label = stringResource(R.string.results_field_provider), value = result.providerName)
                MonospaceInfoRow(label = stringResource(R.string.results_field_ops_validated), value = result.validatedOperationsCount.toString())
                MonospaceInfoRow(label = stringResource(R.string.results_field_compatibility), value = result.compatibilitySummary)
            }
            is PatchExecutionResult.Success -> {
                MonospaceInfoRow(
                    label = stringResource(R.string.results_field_output_apk),
                    value = "${result.outputFileName} (${Formatters.formatBytes(result.outputFileSizeBytes)})"
                )
                MonospaceInfoRow(label = stringResource(R.string.results_field_output_sha256), value = result.outputSha256)
                MonospaceInfoRow(label = stringResource(R.string.results_field_signing_scheme), value = result.signingScheme)
            }
            is PatchExecutionResult.Failed -> {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.results_error_details),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.error
                )
                MonospaceInfoRow(
                    label = "${result.failedStage.name} (${result.errorCode})",
                    value = result.errorMessage
                )
            }
            is PatchExecutionResult.Cancelled -> {
                MonospaceInfoRow(label = stringResource(R.string.results_field_cancelled_stage), value = result.cancelledAtStage.name)
            }
        }

        Spacer(Modifier.height(14.dp))

        if (result is PatchExecutionResult.Success) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onExportApk(result) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(Icons.Outlined.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.results_action_export_apk))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onShareApk(result) },
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.results_action_share))
                    }
                    OutlinedButton(
                        onClick = { onInstallApk(result) },
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(Icons.Outlined.InstallMobile, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.results_action_install))
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onExportReport,
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(Icons.Outlined.SaveAlt, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.results_action_export_report), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onShareReport,
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.results_action_share_report), maxLines = 1)
                    }
                }

                // Clearly disabled APK actions in Phase 1 Simulation Mode (never pretends to export/install unmodified APK)
                OutlinedButton(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(Icons.Outlined.InstallMobile, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.results_action_install))
                }
                Text(
                    text = stringResource(R.string.results_apk_actions_locked),
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textMuted
                )
            }
        }
    }
}

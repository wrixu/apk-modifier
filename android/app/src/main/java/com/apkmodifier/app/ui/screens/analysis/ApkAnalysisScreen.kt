package com.apkmodifier.app.ui.screens.analysis

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apkmodifier.app.R
import com.apkmodifier.app.core.util.Formatters
import com.apkmodifier.app.engine.model.ApkAnalysisStatus
import com.apkmodifier.app.ui.components.EmptyStateCard
import com.apkmodifier.app.ui.components.ErrorRetryCard
import com.apkmodifier.app.ui.components.MonospaceInfoRow
import com.apkmodifier.app.ui.components.StatusPill
import com.apkmodifier.app.ui.components.WorkbenchCard
import com.apkmodifier.app.ui.components.WorkbenchTopBar
import com.apkmodifier.app.ui.theme.LocalExtendedColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ApkAnalysisScreen(
    viewModel: ApkAnalysisViewModel,
    onBack: () -> Unit,
    onBrowseCompatibleMods: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val ext = LocalExtendedColors.current

    val apkPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.onPickApkUri(uri)
        }
    }

    val openPicker = {
        apkPickerLauncher.launch(
            arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*")
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            WorkbenchTopBar(
                title = stringResource(R.string.analysis_title),
                subtitle = state.analysis?.packageName ?: state.analysis?.fileName,
                showBack = true,
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (state.isBusy) {
                item {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            if (state.error != null) {
                item {
                    ErrorRetryCard(
                        title = stringResource(R.string.analysis_status_error),
                        message = state.error ?: "",
                        onRetry = { viewModel.reanalyze() }
                    )
                }
            }

            val apk = state.analysis
            if (apk == null) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.Android,
                        title = stringResource(R.string.analysis_empty_title),
                        body = stringResource(R.string.analysis_empty_body),
                        actionLabel = stringResource(R.string.home_select_apk_button),
                        onAction = openPicker
                    )
                }
            } else {
                item {
                    val statusLabel = when (apk.status) {
                        ApkAnalysisStatus.ANALYZED -> stringResource(R.string.analysis_status_analyzed)
                        ApkAnalysisStatus.PARTIAL -> stringResource(R.string.analysis_status_partial)
                        ApkAnalysisStatus.INVALID_ARCHIVE -> stringResource(R.string.analysis_status_invalid)
                        ApkAnalysisStatus.ERROR -> stringResource(R.string.analysis_status_error)
                    }
                    val (bg, fg) = when (apk.status) {
                        ApkAnalysisStatus.ANALYZED -> ext.successContainer to ext.success
                        ApkAnalysisStatus.PARTIAL -> ext.warningContainer to ext.warning
                        ApkAnalysisStatus.INVALID_ARCHIVE, ApkAnalysisStatus.ERROR ->
                            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
                    }

                    WorkbenchCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = apk.appLabel ?: apk.fileName,
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            StatusPill(text = statusLabel, containerColor = bg, contentColor = fg, dotColor = fg)
                        }

                        if (!apk.errorMessage.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = apk.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.warning
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = ext.border)
                        Spacer(Modifier.height(6.dp))

                        MonospaceInfoRow(
                            label = stringResource(R.string.analysis_field_filename),
                            value = apk.fileName
                        )
                        MonospaceInfoRow(
                            label = stringResource(R.string.analysis_field_package),
                            value = apk.packageName ?: stringResource(R.string.analysis_unavailable)
                        )
                        MonospaceInfoRow(
                            label = stringResource(R.string.analysis_field_app_label),
                            value = apk.appLabel ?: stringResource(R.string.analysis_unavailable)
                        )
                        MonospaceInfoRow(
                            label = stringResource(R.string.analysis_field_version),
                            value = if (apk.versionName != null || apk.versionCode != null) {
                                "${apk.versionName ?: "?"} (code ${apk.versionCode ?: "?"})"
                            } else {
                                stringResource(R.string.analysis_unavailable)
                            }
                        )
                        MonospaceInfoRow(
                            label = stringResource(R.string.analysis_field_size),
                            value = "${Formatters.formatBytes(apk.fileSizeBytes)} (${apk.fileSizeBytes} bytes)"
                        )
                        MonospaceInfoRow(
                            label = stringResource(R.string.analysis_field_min_sdk),
                            value = apk.minSdk?.let { "API $it" } ?: stringResource(R.string.analysis_unavailable)
                        )
                        MonospaceInfoRow(
                            label = stringResource(R.string.analysis_field_target_sdk),
                            value = apk.targetSdk?.let { "API $it" } ?: stringResource(R.string.analysis_unavailable)
                        )
                        MonospaceInfoRow(
                            label = stringResource(R.string.analysis_field_sha256),
                            value = apk.fileSha256 ?: stringResource(R.string.analysis_unavailable)
                        )
                    }
                }

                item {
                    WorkbenchCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stringResource(R.string.analysis_field_signature),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        MonospaceInfoRow(
                            label = stringResource(R.string.analysis_field_status),
                            value = if (apk.signatureInfo.isSigned) {
                                apk.signatureInfo.schemeSummary
                            } else {
                                stringResource(R.string.analysis_unsigned)
                            }
                        )
                        apk.signatureInfo.certSha256?.let { digest ->
                            MonospaceInfoRow(label = stringResource(R.string.analysis_cert_sha256), value = digest)
                        }
                        apk.signatureInfo.certSubject?.let { subject ->
                            MonospaceInfoRow(label = stringResource(R.string.analysis_cert_subject), value = subject)
                        }
                    }
                }

                item {
                    WorkbenchCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.analysis_structure_section),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatusPill(
                                text = stringResource(R.string.analysis_dex_count, apk.dexCount),
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                isMonospace = true
                            )
                            StatusPill(
                                text = stringResource(R.string.analysis_entries_count, apk.archiveEntryCount),
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                isMonospace = true
                            )
                            StatusPill(
                                text = if (apk.hasResourcesArsc) "resources.arsc ✓" else "resources.arsc ✗",
                                containerColor = if (apk.hasResourcesArsc) ext.successContainer else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (apk.hasResourcesArsc) ext.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                isMonospace = true
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        val abiText = if (apk.nativeAbis.isEmpty()) {
                            stringResource(R.string.analysis_abis_none)
                        } else {
                            apk.nativeAbis.joinToString(", ")
                        }
                        Text(
                            text = stringResource(R.string.analysis_abis, abiText),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onBrowseCompatibleMods,
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(stringResource(R.string.analysis_browse_mods))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.reanalyze() },
                                enabled = !state.isBusy,
                                modifier = Modifier.weight(1f),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.analysis_reanalyze))
                            }
                            OutlinedButton(
                                onClick = openPicker,
                                enabled = !state.isBusy,
                                modifier = Modifier.weight(1f),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.analysis_select_other))
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

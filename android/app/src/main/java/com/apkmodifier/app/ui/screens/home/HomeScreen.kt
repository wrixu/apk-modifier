package com.apkmodifier.app.ui.screens.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.automirrored.outlined.ManageSearch
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apkmodifier.app.R
import com.apkmodifier.app.core.updater.AppUpdateStatus
import com.apkmodifier.app.core.util.Formatters
import com.apkmodifier.app.engine.model.ApkAnalysisResult
import com.apkmodifier.app.engine.model.ApkAnalysisStatus
import com.apkmodifier.app.ui.components.EmptyStateCard
import com.apkmodifier.app.ui.components.ErrorRetryCard
import com.apkmodifier.app.ui.components.LoadingSkeletonCard
import com.apkmodifier.app.ui.components.ModificationCard
import com.apkmodifier.app.ui.components.OfflineModeBanner
import com.apkmodifier.app.ui.components.SectionHeader
import com.apkmodifier.app.ui.components.StatusPill
import com.apkmodifier.app.ui.components.WorkbenchCard
import com.apkmodifier.app.ui.theme.LocalExtendedColors
import com.apkmodifier.app.ui.theme.MonoBadgeStyle
import com.apkmodifier.app.ui.theme.MonoCodeStyle

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenAnalysis: () -> Unit,
    onOpenLibrary: (compatibleOnly: Boolean) -> Unit,
    onOpenModificationDetails: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val installPermMsg = stringResource(R.string.update_install_permission_hint)

    LaunchedEffect(state.updateMessage) {
        val msg = state.updateMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearUpdateMessage()
        }
    }

    val apkPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.onApkUriPicked(uri)
        }
    }

    val launchApkPicker = {
        apkPickerLauncher.launch(
            arrayOf(
                "application/vnd.android.package-archive",
                "application/octet-stream",
                "*/*"
            )
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isWide = maxWidth >= 760.dp

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    HomeBrandingHeader(
                        isOffline = state.isOffline,
                        isSyncing = state.isSyncingCatalog,
                        onSyncClick = { viewModel.syncCatalog() }
                    )
                }

                val updateStatus = state.updateStatus
                if (updateStatus is AppUpdateStatus.UpdateAvailable ||
                    updateStatus is AppUpdateStatus.Downloading ||
                    updateStatus is AppUpdateStatus.ReadyToInstall ||
                    (updateStatus is AppUpdateStatus.Error && updateStatus.retryableUpdate != null)
                ) {
                    item {
                        AppUpdateCard(
                            status = updateStatus,
                            onDownloadClick = { viewModel.downloadAppUpdate() },
                            onInstallClick = { apkFile ->
                                viewModel.installAppUpdate(context, apkFile, installPermMsg)
                            }
                        )
                    }
                }

                if (state.isOffline) {
                    item {
                        OfflineModeBanner(
                            onSyncClick = if (!state.offlineModeForced) {
                                { viewModel.syncCatalog() }
                            } else null
                        )
                    }
                }

                if (state.importError != null) {
                    item {
                        ErrorRetryCard(
                            title = stringResource(R.string.analysis_status_error),
                            message = state.importError ?: "",
                            onRetry = {
                                viewModel.dismissImportError()
                                launchApkPicker()
                            }
                        )
                    }
                }

                item {
                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            SelectApkCard(
                                isImporting = state.isImportingApk,
                                onSelectClick = launchApkPicker,
                                modifier = Modifier.weight(1f)
                            )
                            ActiveApkCard(
                                apk = state.selectedApk,
                                onAnalyzeClick = onOpenAnalysis,
                                onCompatibleModsClick = { onOpenLibrary(true) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            SelectApkCard(
                                isImporting = state.isImportingApk,
                                onSelectClick = launchApkPicker
                            )
                            ActiveApkCard(
                                apk = state.selectedApk,
                                onAnalyzeClick = onOpenAnalysis,
                                onCompatibleModsClick = { onOpenLibrary(true) }
                            )
                        }
                    }
                }

                item {
                    SectionHeader(
                        title = stringResource(R.string.home_featured_mods_title),
                        actionText = stringResource(R.string.home_browse_library),
                        onActionClick = { onOpenLibrary(false) }
                    )
                }

                item {
                    when {
                        state.isSyncingCatalog && state.featuredMods.isEmpty() -> {
                            LoadingSkeletonCard()
                        }
                        state.featuredMods.isEmpty() -> {
                            EmptyStateCard(
                                icon = Icons.AutoMirrored.Outlined.LibraryBooks,
                                title = stringResource(R.string.library_empty_title),
                                body = state.syncError ?: stringResource(R.string.library_empty_body),
                                actionLabel = stringResource(R.string.action_sync_now),
                                onAction = { viewModel.syncCatalog() }
                            )
                        }
                        else -> {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(state.featuredMods, key = { it.item.metadata.id }) { mod ->
                                    ModificationCard(
                                        item = mod.item,
                                        compatibilityStatus = mod.compatibility,
                                        onClick = { onOpenModificationDetails(mod.item.metadata.id) },
                                        modifier = Modifier.width(308.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    SectionHeader(
                        title = stringResource(R.string.home_recent_apks_title)
                    )
                }

                if (state.recentApks.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Outlined.FolderZip,
                            title = stringResource(R.string.home_no_apk_selected_title),
                            body = stringResource(R.string.home_recent_apks_empty)
                        )
                    }
                } else {
                    items(state.recentApks, key = { it.id }) { recent ->
                        RecentApkRowCard(
                            apk = recent,
                            isSelected = recent.id == state.selectedApk?.id,
                            onSelect = { viewModel.selectRecentApk(recent.id) },
                            onAnalyze = {
                                viewModel.selectRecentApk(recent.id)
                                onOpenAnalysis()
                            },
                            onDelete = { viewModel.deleteRecentApk(recent.id) }
                        )
                    }
                }

                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun HomeBrandingHeader(
    isOffline: Boolean,
    isSyncing: Boolean,
    onSyncClick: () -> Unit
) {
    val ext = LocalExtendedColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Android,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
        }

        Spacer(Modifier.width(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            StatusPill(
                text = if (isOffline) stringResource(R.string.status_offline) else stringResource(R.string.status_online),
                containerColor = if (isOffline) MaterialTheme.colorScheme.surfaceVariant else ext.successContainer,
                contentColor = if (isOffline) MaterialTheme.colorScheme.onSurfaceVariant else ext.success,
                dotColor = if (isOffline) ext.textMuted else ext.success
            )
            IconButton(onClick = onSyncClick, enabled = !isSyncing) {
                if (isSyncing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Sync,
                        contentDescription = stringResource(R.string.action_sync_now),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectApkCard(
    isImporting: Boolean,
    onSelectClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    WorkbenchCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.FileOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = stringResource(R.string.home_select_apk_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onSelectClick,
            enabled = !isImporting,
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small
        ) {
            if (isImporting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(stringResource(R.string.home_select_apk_button))
        }
    }
}

@Composable
private fun ActiveApkCard(
    apk: ApkAnalysisResult?,
    onAnalyzeClick: () -> Unit,
    onCompatibleModsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalExtendedColors.current
    WorkbenchCard(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.home_selected_apk_section).uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        if (apk == null) {
            Text(
                text = stringResource(R.string.home_no_apk_selected_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = apk.appLabel ?: apk.fileName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                val statusOk = apk.status == ApkAnalysisStatus.ANALYZED || apk.status == ApkAnalysisStatus.PARTIAL
                StatusPill(
                    text = if (statusOk) stringResource(R.string.home_status_apk_ok) else apk.status.name,
                    containerColor = if (statusOk) ext.successContainer else MaterialTheme.colorScheme.errorContainer,
                    contentColor = if (statusOk) ext.success else MaterialTheme.colorScheme.error,
                    isMonospace = true
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = apk.packageName ?: apk.fileName,
                style = MonoCodeStyle,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    text = Formatters.formatBytes(apk.fileSizeBytes),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    isMonospace = true
                )
                apk.versionName?.let { ver ->
                    StatusPill(
                        text = "v$ver (${apk.versionCode ?: "?"})",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        isMonospace = true
                    )
                }
                if (apk.signatureInfo.isSigned) {
                    Icon(
                        imageVector = Icons.Outlined.VerifiedUser,
                        contentDescription = null,
                        tint = ext.success,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onAnalyzeClick,
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ManageSearch,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.home_analyze_apk), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = onCompatibleModsClick,
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(stringResource(R.string.home_find_compatible), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun RecentApkRowCard(
    apk: ApkAnalysisResult,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onAnalyze: () -> Unit,
    onDelete: () -> Unit
) {
    WorkbenchCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onAnalyze,
        borderColor = if (isSelected) MaterialTheme.colorScheme.primary else LocalExtendedColors.current.border
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = apk.appLabel ?: apk.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    AnimatedVisibility(visible = isSelected) {
                        StatusPill(
                            text = stringResource(R.string.home_status_active),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary,
                            isMonospace = true
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = apk.packageName ?: apk.fileName,
                    style = MonoBadgeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${Formatters.formatBytes(apk.fileSizeBytes)} • ${Formatters.formatTimestamp(apk.analyzedAtEpochMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalExtendedColors.current.textMuted
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!isSelected) {
                    OutlinedButton(onClick = onSelect, shape = MaterialTheme.shapes.small) {
                        Text(stringResource(R.string.home_action_use), style = MaterialTheme.typography.labelMedium)
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.action_clear),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun AppUpdateCard(
    status: AppUpdateStatus,
    onDownloadClick: () -> Unit,
    onInstallClick: (java.io.File) -> Unit
) {
    val ext = LocalExtendedColors.current
    WorkbenchCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    ) {
        when (status) {
            is AppUpdateStatus.UpdateAvailable -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.update_available_title, status.update.latestVersionName),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (!status.update.releaseNotes.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = status.update.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!status.update.downloadUrl.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onDownloadClick,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(stringResource(R.string.update_action_download))
                    }
                }
            }

            is AppUpdateStatus.Downloading -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.update_downloading_title, status.update.latestVersionName),
                        style = MaterialTheme.typography.titleSmall
                    )
                    if (status.totalBytes > 0L) {
                        Text(
                            text = "${(status.progress * 100).toInt()}%",
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (status.totalBytes > 0L) {
                    LinearProgressIndicator(
                        progress = { status.progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            is AppUpdateStatus.ReadyToInstall -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.InstallMobile,
                        contentDescription = null,
                        tint = ext.success
                    )
                    Text(
                        text = stringResource(R.string.update_ready_title, status.update.latestVersionName),
                        style = MaterialTheme.typography.titleSmall,
                        color = ext.success
                    )
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { onInstallClick(status.apkFile) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(stringResource(R.string.update_action_install))
                }
            }

            is AppUpdateStatus.Error -> {
                Text(
                    text = status.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onDownloadClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(stringResource(R.string.action_retry))
                }
            }

            else -> Unit
        }
    }
}

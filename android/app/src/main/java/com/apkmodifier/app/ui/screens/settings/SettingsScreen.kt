package com.apkmodifier.app.ui.screens.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apkmodifier.app.BuildConfig
import com.apkmodifier.app.R
import com.apkmodifier.app.core.localization.AppLanguage
import com.apkmodifier.app.core.updater.AppUpdateStatus
import com.apkmodifier.app.core.util.Formatters
import com.apkmodifier.app.data.local.prefs.AppThemeMode
import com.apkmodifier.app.ui.components.SectionHeader
import com.apkmodifier.app.ui.components.WorkbenchCard
import com.apkmodifier.app.ui.components.WorkbenchTopBar
import com.apkmodifier.app.ui.theme.LocalExtendedColors
import com.apkmodifier.app.ui.theme.MonoBadgeStyle

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val ext = LocalExtendedColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val installPermMsg = stringResource(R.string.update_install_permission_hint)

    var apiUrlInput by remember(state.preferences.apiBaseUrl) {
        mutableStateOf(state.preferences.apiBaseUrl)
    }

    LaunchedEffect(Unit) {
        viewModel.refreshStorageStats()
    }

    LaunchedEffect(state.feedbackMessage) {
        val msg = state.feedbackMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    val invalidUrlMsg = stringResource(R.string.settings_api_url_invalid)
    val savedUrlMsg = stringResource(R.string.settings_api_url_saved)
    val clearedMsg = stringResource(R.string.settings_cleared_msg)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            WorkbenchTopBar(title = stringResource(R.string.settings_title))
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                SectionHeader(title = stringResource(R.string.settings_section_appearance))
                Spacer(Modifier.height(8.dp))
                WorkbenchCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.settings_language),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(6.dp))
                    LanguageRadioRow(
                        label = stringResource(R.string.settings_language_en),
                        selected = state.preferences.language == AppLanguage.ENGLISH,
                        onSelect = { viewModel.setLanguage(AppLanguage.ENGLISH) }
                    )
                    LanguageRadioRow(
                        label = stringResource(R.string.settings_language_ar),
                        selected = state.preferences.language == AppLanguage.ARABIC,
                        onSelect = { viewModel.setLanguage(AppLanguage.ARABIC) }
                    )
                    LanguageRadioRow(
                        label = stringResource(R.string.settings_language_fr),
                        selected = state.preferences.language == AppLanguage.FRENCH,
                        onSelect = { viewModel.setLanguage(AppLanguage.FRENCH) }
                    )

                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = ext.border)
                    Spacer(Modifier.height(10.dp))

                    Text(
                        text = stringResource(R.string.settings_theme),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(6.dp))
                    LanguageRadioRow(
                        label = stringResource(R.string.settings_theme_dark),
                        selected = state.preferences.themeMode == AppThemeMode.DARK,
                        onSelect = { viewModel.setThemeMode(AppThemeMode.DARK) }
                    )
                    LanguageRadioRow(
                        label = stringResource(R.string.settings_theme_light),
                        selected = state.preferences.themeMode == AppThemeMode.LIGHT,
                        onSelect = { viewModel.setThemeMode(AppThemeMode.LIGHT) }
                    )
                    LanguageRadioRow(
                        label = stringResource(R.string.settings_theme_system),
                        selected = state.preferences.themeMode == AppThemeMode.SYSTEM,
                        onSelect = { viewModel.setThemeMode(AppThemeMode.SYSTEM) }
                    )
                }
            }

            item {
                SectionHeader(title = stringResource(R.string.settings_section_offline_network))
                Spacer(Modifier.height(8.dp))
                WorkbenchCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_offline_mode),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = stringResource(R.string.settings_offline_mode_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Switch(
                            checked = state.preferences.offlineModeForced,
                            onCheckedChange = viewModel::setOfflineModeForced
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    val syncTime = if (state.preferences.lastSyncEpochMs > 0L) {
                        Formatters.formatTimestamp(state.preferences.lastSyncEpochMs)
                    } else {
                        stringResource(R.string.settings_never_synced)
                    }
                    Text(
                        text = stringResource(R.string.settings_last_sync, syncTime),
                        style = MonoBadgeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.syncNow() },
                        enabled = !state.isSyncing,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(stringResource(R.string.action_sync_now))
                    }

                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = ext.border)
                    Spacer(Modifier.height(12.dp))

                    OutlinedTextField(
                        value = apiUrlInput,
                        onValueChange = { apiUrlInput = it },
                        label = { Text(stringResource(R.string.settings_api_url)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MonoBadgeStyle
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.updateApiUrl(apiUrlInput, invalidUrlMsg, savedUrlMsg) },
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(stringResource(R.string.settings_action_save))
                        }
                        OutlinedButton(
                            onClick = { viewModel.resetApiUrl(savedUrlMsg) },
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(stringResource(R.string.settings_action_reset))
                        }
                    }
                }
            }

            item {
                SectionHeader(title = stringResource(R.string.settings_section_storage))
                Spacer(Modifier.height(8.dp))
                WorkbenchCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(
                            R.string.settings_storage_temp,
                            Formatters.formatBytes(state.storage.tempBytes)
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(
                            R.string.settings_storage_recipes,
                            Formatters.formatBytes(state.storage.recipesBytes),
                            state.storage.downloadedRecipeCount
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.clearTempFiles(clearedMsg) },
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = stringResource(R.string.settings_clear_temp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = { viewModel.clearRecipeCache(clearedMsg) },
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = stringResource(R.string.settings_clear_cache),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            item {
                SectionHeader(title = stringResource(R.string.settings_section_privacy))
                Spacer(Modifier.height(8.dp))
                WorkbenchCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.settings_privacy_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                SectionHeader(title = stringResource(R.string.settings_section_about))
                Spacer(Modifier.height(8.dp))
                WorkbenchCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(
                            R.string.settings_about_version,
                            BuildConfig.VERSION_NAME,
                            BuildConfig.VERSION_CODE
                        ),
                        style = MonoBadgeStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(10.dp))
                    when (val upd = state.updateStatus) {
                        AppUpdateStatus.Checking -> {
                            OutlinedButton(
                                onClick = {},
                                enabled = false,
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.update_checking))
                            }
                        }

                        is AppUpdateStatus.UpToDate -> {
                            Text(
                                text = stringResource(R.string.update_up_to_date),
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.success
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { viewModel.checkForUpdates() },
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(stringResource(R.string.update_action_check))
                            }
                        }

                        is AppUpdateStatus.UpdateAvailable -> {
                            Text(
                                text = stringResource(R.string.update_available_title, upd.update.latestVersionName),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (!upd.update.downloadUrl.isNullOrBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Button(
                                    onClick = { viewModel.downloadUpdate() },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Text(stringResource(R.string.update_action_download))
                                }
                            }
                        }

                        is AppUpdateStatus.Downloading -> {
                            Text(
                                text = stringResource(R.string.update_downloading_title, upd.update.latestVersionName),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(Modifier.height(6.dp))
                            if (upd.totalBytes > 0L) {
                                LinearProgressIndicator(progress = { upd.progress }, modifier = Modifier.fillMaxWidth())
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }

                        is AppUpdateStatus.ReadyToInstall -> {
                            Text(
                                text = stringResource(R.string.update_ready_title, upd.update.latestVersionName),
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.success
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = { viewModel.installUpdate(context, upd.apkFile, installPermMsg) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(stringResource(R.string.update_action_install))
                            }
                        }

                        is AppUpdateStatus.Error -> {
                            Text(
                                text = upd.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    if (upd.retryableUpdate != null) viewModel.downloadUpdate()
                                    else viewModel.checkForUpdates()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(stringResource(R.string.action_retry))
                            }
                        }

                        AppUpdateStatus.Idle -> {
                            OutlinedButton(
                                onClick = { viewModel.checkForUpdates() },
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(stringResource(R.string.update_action_check))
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
private fun LanguageRadioRow(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

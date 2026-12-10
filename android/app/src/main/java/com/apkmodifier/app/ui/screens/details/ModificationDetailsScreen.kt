package com.apkmodifier.app.ui.screens.details

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apkmodifier.app.BuildConfig
import com.apkmodifier.app.R
import com.apkmodifier.app.engine.model.CompatibilityStatus
import com.apkmodifier.app.engine.model.ParameterInputType
import com.apkmodifier.app.engine.model.RecipeParameterSpec
import com.apkmodifier.app.ui.components.CompatibilityBadge
import com.apkmodifier.app.ui.components.EmptyStateCard
import com.apkmodifier.app.ui.components.EngineFoundationBanner
import com.apkmodifier.app.ui.components.ErrorRetryCard
import com.apkmodifier.app.ui.components.LoadingSkeletonCard
import com.apkmodifier.app.ui.components.StatusPill
import com.apkmodifier.app.ui.components.WorkbenchCard
import com.apkmodifier.app.ui.components.WorkbenchTopBar
import com.apkmodifier.app.ui.components.categoryDisplayName
import com.apkmodifier.app.ui.theme.LocalExtendedColors
import com.apkmodifier.app.ui.theme.MonoBadgeStyle
import com.apkmodifier.app.ui.theme.MonoCodeStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModificationDetailsScreen(
    viewModel: ModificationDetailsViewModel,
    modificationId: String,
    onBack: () -> Unit,
    onApplyModification: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val ext = LocalExtendedColors.current

    var activeImageParamKey by remember { mutableStateOf("logo_image") }

    LaunchedEffect(modificationId) {
        viewModel.load(modificationId)
    }

    val apkPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.onApkPicked(uri)
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.onAssetImagePicked(activeImageParamKey, uri)
        }
    }

    val item = state.item
    val meta = item?.metadata
    val parameters = item?.cachedRecipe?.parameters?.takeIf { it.isNotEmpty() }
        ?: meta?.parameters.orEmpty()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            WorkbenchTopBar(
                title = stringResource(R.string.details_title),
                subtitle = meta?.id,
                showBack = true,
                onBack = onBack
            )
        }
    ) { innerPadding ->
        if (meta == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LoadingSkeletonCard()
                EmptyStateCard(
                    title = stringResource(R.string.library_empty_title),
                    body = stringResource(R.string.library_empty_body)
                )
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                WorkbenchCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = categoryDisplayName(meta.category),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                        CompatibilityBadge(
                            status = state.compatibilityReport?.status ?: CompatibilityStatus.UNKNOWN
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    Text(
                        text = meta.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = meta.description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPill(
                            text = "v${meta.version}",
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            isMonospace = true
                        )
                        StatusPill(
                            text = stringResource(R.string.details_schema_version, 2),
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            isMonospace = true
                        )
                        StatusPill(
                            text = meta.author,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.details_checksum_label, meta.recipeSha256.take(24) + "…"),
                        style = MonoBadgeStyle,
                        color = ext.textMuted
                    )
                }
            }

            if (state.actionError != null) {
                item {
                    ErrorRetryCard(
                        title = stringResource(R.string.library_error_title),
                        message = state.actionError ?: "",
                        onRetry = {
                            viewModel.clearError()
                        }
                    )
                }
            }

            if (parameters.isNotEmpty()) {
                item {
                    WorkbenchCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stringResource(R.string.details_parameters_section),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        parameters.forEach { spec ->
                            ParameterEditorRow(
                                spec = spec,
                                currentValue = state.parameterValues[spec.key] ?: spec.defaultValue,
                                selectedAssetName = state.selectedAssetNames[spec.key],
                                onValueChange = { viewModel.updateParameter(spec.key, it) },
                                onPickImageClick = {
                                    activeImageParamKey = spec.key
                                    imagePickerLauncher.launch(
                                        arrayOf("image/png", "image/webp", "image/jpeg", "image/*")
                                    )
                                },
                                onClearImageClick = { viewModel.clearAssetImage(spec.key) }
                            )
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }
            }

            if (meta.previewScreenshots.isNotEmpty()) {
                item {
                    WorkbenchCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.details_changes_section),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(10.dp))
                        meta.previewScreenshots.forEach { card ->
                            val accent = runCatching {
                                Color(android.graphics.Color.parseColor(card.accentHex))
                            }.getOrElse { MaterialTheme.colorScheme.primary }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(1.dp, accent.copy(alpha = 0.35f), MaterialTheme.shapes.small)
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = card.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = card.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = card.beforeLabel,
                                        style = MonoBadgeStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = card.afterLabel,
                                        style = MonoBadgeStyle,
                                        color = accent,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                WorkbenchCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.details_compatibility_section),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(
                            R.string.library_versions_supported,
                            meta.compatibility.supportedVersionsLabel
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    val report = state.compatibilityReport
                    if (report == null || report.status == CompatibilityStatus.UNKNOWN) {
                        Text(
                            text = stringResource(R.string.compat_unknown),
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.warning
                        )
                    } else {
                        report.checks.forEach { check ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (check.passed) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (check.passed) ext.success else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = check.ruleName,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Text(
                                        text = check.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                WorkbenchCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.details_requirements_section),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        meta.dependencies.forEach { dep ->
                            StatusPill(
                                text = dep,
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                isMonospace = true
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.details_changes_section),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(6.dp))
                    meta.expectedChanges.forEach { change ->
                        Text(
                            text = "• $change",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                    if (item.cachedRecipe != null) {
                        Spacer(Modifier.height(10.dp))
                        item.cachedRecipe.operations.forEach { op ->
                            Text(
                                text = "[${op::class.simpleName}] ${op.targetPath}",
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            item {
                WorkbenchCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlayCircleOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.details_tutorial_section),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    if (!meta.tutorialUrl.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(meta.tutorialUrl))
                                runCatching { context.startActivity(intent) }
                            },
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(stringResource(R.string.details_tutorial_open))
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.details_tutorial_pending),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (meta.warnings.isNotEmpty() || meta.limitations.isNotEmpty()) {
                item {
                    WorkbenchCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = ext.warning.copy(alpha = 0.45f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = ext.warning
                            )
                            Text(
                                text = stringResource(R.string.details_warnings_section),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        (meta.warnings + meta.limitations).forEach { w ->
                            Text(
                                text = "• $w",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            item {
                val isReal = BuildConfig.ENGINE_REAL_PATCHING_ENABLED
                EngineFoundationBanner(
                    isRealEngine = isReal,
                    title = stringResource(if (isReal) R.string.engine_badge_real else R.string.engine_badge_mock),
                    body = stringResource(if (isReal) R.string.details_real_disclaimer else R.string.details_mock_disclaimer)
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.downloadForOffline() },
                        enabled = !state.isDownloadingRecipe && !item.isDownloadedOffline,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small
                    ) {
                        if (state.isDownloadingRecipe) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.details_downloading))
                        } else if (item.isDownloadedOffline) {
                            Icon(
                                imageVector = Icons.Outlined.Verified,
                                contentDescription = null,
                                tint = ext.success,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.details_cached_verified))
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.DownloadForOffline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.details_download_offline))
                        }
                    }

                    if (state.activeApk == null) {
                        Button(
                            onClick = {
                                apkPickerLauncher.launch(
                                    arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*")
                                )
                            },
                            enabled = !state.isSelectingApk,
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(stringResource(R.string.details_select_apk_first))
                        }
                    } else {
                        Button(
                            onClick = {
                                if (viewModel.prepareForProcessing()) {
                                    onApplyModification(meta.id)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Icon(
                                imageVector = if (BuildConfig.ENGINE_REAL_PATCHING_ENABLED) Icons.Outlined.AutoFixHigh else Icons.Outlined.Science,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(
                                    if (BuildConfig.ENGINE_REAL_PATCHING_ENABLED) {
                                        R.string.details_apply_button_real
                                    } else {
                                        R.string.details_apply_button
                                    }
                                )
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ParameterEditorRow(
    spec: RecipeParameterSpec,
    currentValue: String,
    selectedAssetName: String?,
    onValueChange: (String) -> Unit,
    onPickImageClick: () -> Unit,
    onClearImageClick: () -> Unit
) {
    val colorSwatches = listOf(
        "#FFDC2626",
        "#FF38BDF8",
        "#FF34D399",
        "#FFA78BFA",
        "#FFF59E0B",
        "#80000000",
        "#FF080B0F"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        when (spec.type) {
            ParameterInputType.TEXT -> {
                OutlinedTextField(
                    value = currentValue,
                    onValueChange = onValueChange,
                    label = { Text(spec.label) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    supportingText = spec.helperText?.let { help -> { Text(help) } }
                )
            }

            ParameterInputType.COLOR_HEX -> {
                val parsedColor = runCatching {
                    Color(android.graphics.Color.parseColor(currentValue))
                }.getOrElse { Color(0xFFDC2626) }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(parsedColor)
                            .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    )
                    OutlinedTextField(
                        value = currentValue,
                        onValueChange = onValueChange,
                        label = { Text(spec.label) },
                        singleLine = true,
                        textStyle = MonoCodeStyle,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    colorSwatches.forEach { hex ->
                        val swatchColor = Color(android.graphics.Color.parseColor(hex))
                        val isSelected = currentValue.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                                .clickable { onValueChange(hex) }
                        )
                    }
                }
                if (!spec.helperText.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = spec.helperText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            ParameterInputType.BOOLEAN -> {
                val checked = currentValue.equals("true", ignoreCase = true)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(spec.label, style = MaterialTheme.typography.titleSmall)
                        if (!spec.helperText.isNullOrBlank()) {
                            Text(
                                text = spec.helperText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = checked,
                        onCheckedChange = { onValueChange(it.toString()) }
                    )
                }
            }

            ParameterInputType.SELECT -> {
                Text(spec.label, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    spec.options.forEach { option ->
                        FilterChip(
                            selected = currentValue == option,
                            onClick = { onValueChange(option) },
                            label = { Text(option, style = MonoBadgeStyle) }
                        )
                    }
                }
                if (!spec.helperText.isNullOrBlank()) {
                    Text(
                        text = spec.helperText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            ParameterInputType.IMAGE_ASSET -> {
                Text(spec.label, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (!selectedAssetName.isNullOrBlank()) {
                        stringResource(R.string.details_image_selected, selectedAssetName)
                    } else {
                        stringResource(R.string.details_builtin_badge)
                    },
                    style = MonoBadgeStyle,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onPickImageClick,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.details_pick_image))
                    }
                    if (!selectedAssetName.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = onClearImageClick,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(stringResource(R.string.details_clear_image))
                        }
                    }
                }
            }
        }
    }
}

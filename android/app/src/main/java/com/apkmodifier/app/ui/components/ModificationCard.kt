package com.apkmodifier.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.apkmodifier.app.R
import com.apkmodifier.app.data.repository.CachedModificationItem
import com.apkmodifier.app.engine.model.CompatibilityStatus
import com.apkmodifier.app.engine.model.ModificationCategory
import com.apkmodifier.app.ui.theme.LocalExtendedColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModificationCard(
    item: CachedModificationItem,
    compatibilityStatus: CompatibilityStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val meta = item.metadata
    val ext = LocalExtendedColors.current

    WorkbenchCard(
        modifier = modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    text = categoryDisplayName(meta.category),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary
                )
                if (meta.isFeatured) {
                    Icon(
                        imageVector = Icons.Outlined.Star,
                        contentDescription = null,
                        tint = ext.warning,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            CompatibilityBadge(status = compatibilityStatus)
        }

        Spacer(Modifier.height(10.dp))

        Text(
            text = meta.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(Modifier.height(4.dp))

        Text(
            text = meta.summary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val targetLabel = if (meta.compatibility.targetPackages.contains("*")) {
                stringResource(R.string.library_any_compatible_apk)
            } else {
                meta.compatibility.targetPackages.joinToString(", ")
            }
            Text(
                text = stringResource(R.string.library_supported_target, targetLabel),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.library_versions_supported, meta.compatibility.supportedVersionsLabel),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (meta.dependencies.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.library_dependencies_label, meta.dependencies.joinToString(", ")),
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.height(10.dp))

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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = if (item.isDownloadedOffline) Icons.Outlined.OfflinePin else Icons.Outlined.CloudDone,
                    contentDescription = null,
                    tint = if (item.isDownloadedOffline) ext.success else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (item.isDownloadedOffline) {
                        stringResource(R.string.library_cached_badge)
                    } else {
                        stringResource(R.string.library_remote_badge)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (item.isDownloadedOffline) ext.success else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun categoryDisplayName(category: ModificationCategory): String = when (category) {
    ModificationCategory.UI_THEMING -> stringResource(R.string.cat_ui_theming)
    ModificationCategory.LOCALIZATION -> stringResource(R.string.cat_localization)
    ModificationCategory.LAYOUT_UX -> stringResource(R.string.cat_layout_ux)
    ModificationCategory.DEVELOPER_TOOLS -> stringResource(R.string.cat_developer_tools)
    ModificationCategory.UTILITIES -> stringResource(R.string.cat_utilities)
    ModificationCategory.PERFORMANCE -> stringResource(R.string.cat_performance)
}

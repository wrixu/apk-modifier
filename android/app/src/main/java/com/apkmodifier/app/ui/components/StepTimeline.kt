package com.apkmodifier.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.apkmodifier.app.R
import com.apkmodifier.app.engine.model.ProcessingStage
import com.apkmodifier.app.engine.model.StageState
import com.apkmodifier.app.engine.model.StageStatus
import com.apkmodifier.app.ui.theme.LocalExtendedColors
import com.apkmodifier.app.ui.theme.MonoBadgeStyle

@Composable
fun StagePipelineTimeline(
    stages: List<StageState>,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        stages.forEachIndexed { index, state ->
            StageTimelineItem(
                state = state,
                isLast = index == stages.lastIndex
            )
        }
    }
}

@Composable
private fun StageTimelineItem(
    state: StageState,
    isLast: Boolean
) {
    val ext = LocalExtendedColors.current
    val stageTitle = when (state.stage) {
        ProcessingStage.PREPARING_APK -> stringResource(R.string.stage_preparing_apk)
        ProcessingStage.CHECKING_COMPATIBILITY -> stringResource(R.string.stage_checking_compatibility)
        ProcessingStage.PREPARING_MODIFICATION -> stringResource(R.string.stage_preparing_modification)
        ProcessingStage.APPLYING_CHANGES -> stringResource(R.string.stage_applying_changes)
        ProcessingStage.REBUILDING_APK -> stringResource(R.string.stage_rebuilding_apk)
        ProcessingStage.SIGNING_APK -> stringResource(R.string.stage_signing_apk)
        ProcessingStage.VERIFYING_OUTPUT -> stringResource(R.string.stage_verifying_output)
    }

    val statusText = when (state.status) {
        StageStatus.PENDING -> stringResource(R.string.stage_status_pending)
        StageStatus.RUNNING -> stringResource(R.string.stage_status_running)
        StageStatus.COMPLETED -> stringResource(R.string.stage_status_completed)
        StageStatus.FAILED -> stringResource(R.string.stage_status_failed)
        StageStatus.SKIPPED -> stringResource(R.string.stage_status_skipped)
    }

    val accentColor by animateColorAsState(
        targetValue = when (state.status) {
            StageStatus.PENDING -> ext.textMuted
            StageStatus.RUNNING -> MaterialTheme.colorScheme.primary
            StageStatus.COMPLETED -> ext.success
            StageStatus.FAILED -> MaterialTheme.colorScheme.error
            StageStatus.SKIPPED -> ext.textMuted
        },
        label = "stageColor"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(32.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.14f))
                    .border(1.5.dp, accentColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                when (state.status) {
                    StageStatus.RUNNING -> CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = accentColor
                    )
                    StageStatus.COMPLETED -> Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(14.dp)
                    )
                    StageStatus.FAILED -> Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(14.dp)
                    )
                    StageStatus.SKIPPED -> Icon(
                        imageVector = Icons.Outlined.Remove,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(14.dp)
                    )
                    StageStatus.PENDING -> Text(
                        text = "${state.stage.orderIndex + 1}",
                        style = MonoBadgeStyle,
                        color = accentColor
                    )
                }
            }
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(26.dp)
                        .background(accentColor.copy(alpha = 0.35f))
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (isLast) 0.dp else 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stageTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (state.status == StageStatus.PENDING) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                Text(
                    text = statusText,
                    style = MonoBadgeStyle,
                    color = accentColor
                )
            }
            if (!state.detail.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = state.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }
    }
}

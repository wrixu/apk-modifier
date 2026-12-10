package com.apkmodifier.app.ui.screens.processing

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apkmodifier.app.R
import com.apkmodifier.app.ui.components.EngineFoundationBanner
import com.apkmodifier.app.ui.components.ErrorRetryCard
import com.apkmodifier.app.ui.components.StagePipelineTimeline
import com.apkmodifier.app.ui.components.WorkbenchCard
import com.apkmodifier.app.ui.components.WorkbenchTopBar
import com.apkmodifier.app.ui.theme.LocalExtendedColors
import com.apkmodifier.app.ui.theme.MonoBadgeStyle
import com.apkmodifier.app.ui.theme.MonoCodeStyle
import kotlin.math.roundToInt

@Composable
fun ProcessingScreen(
    viewModel: ProcessingViewModel,
    modificationId: String,
    onBack: () -> Unit,
    onOpenResults: (runId: String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val p = state.processing
    val ext = LocalExtendedColors.current
    val logListState = rememberLazyListState()

    LaunchedEffect(modificationId) {
        viewModel.startIfNeeded(modificationId)
    }

    LaunchedEffect(p.logs.size) {
        if (p.logs.isNotEmpty()) {
            logListState.animateScrollToItem(p.logs.lastIndex)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            WorkbenchTopBar(
                title = stringResource(R.string.processing_title),
                subtitle = p.modificationTitle.ifBlank { modificationId },
                showBack = !p.isRunning,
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
            item {
                EngineFoundationBanner(
                    isRealEngine = !p.isSimulatedProvider,
                    title = stringResource(
                        if (p.isSimulatedProvider) R.string.processing_mock_banner_title
                        else R.string.processing_real_banner_title
                    ),
                    body = stringResource(
                        if (p.isSimulatedProvider) R.string.processing_mock_banner_body
                        else R.string.processing_real_banner_body
                    )
                )
            }

            if (state.startupError != null) {
                item {
                    ErrorRetryCard(
                        title = stringResource(R.string.results_status_failed),
                        message = state.startupError ?: "",
                        onRetry = { viewModel.retry(modificationId) }
                    )
                }
            }

            item {
                WorkbenchCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = p.modificationTitle.ifBlank { modificationId },
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = p.apkPackageName ?: p.apkFileName,
                                style = MonoBadgeStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = "${(p.overallProgress * 100).roundToInt()}%",
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { p.overallProgress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(MaterialTheme.shapes.extraSmall)
                    )
                }
            }

            item {
                WorkbenchCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.processing_pipeline_stages),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    StagePipelineTimeline(stages = p.stages)
                }
            }

            item {
                WorkbenchCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.processing_console_logs),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(
                        state = logListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.background)
                            .border(1.dp, ext.border, MaterialTheme.shapes.small)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(p.logs) { line ->
                            Text(
                                text = line,
                                style = MonoCodeStyle,
                                color = when {
                                    line.contains("[ERROR]") || line.contains("[SECURITY]") -> MaterialTheme.colorScheme.error
                                    line.contains("[SIMULATION]") -> ext.warning
                                    line.contains("[DONE]") || line.contains("[SIGN]") -> ext.success
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }

            item {
                val finalResult = p.finalResult
                if (p.isRunning) {
                    OutlinedButton(
                        onClick = { viewModel.cancelRun() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                } else if (finalResult != null) {
                    Button(
                        onClick = { onOpenResults(finalResult.runId) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(stringResource(R.string.processing_view_results))
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

package com.apkmodifier.app.ui.screens.library

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apkmodifier.app.R
import com.apkmodifier.app.engine.model.ModificationCategory
import com.apkmodifier.app.ui.components.EmptyStateCard
import com.apkmodifier.app.ui.components.ErrorRetryCard
import com.apkmodifier.app.ui.components.LoadingSkeletonCard
import com.apkmodifier.app.ui.components.ModificationCard
import com.apkmodifier.app.ui.components.OfflineModeBanner
import com.apkmodifier.app.ui.components.WorkbenchTopBar
import com.apkmodifier.app.ui.components.categoryDisplayName

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    initialCompatibleOnly: Boolean,
    onOpenModificationDetails: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(initialCompatibleOnly) {
        viewModel.setInitialCompatibleOnly(initialCompatibleOnly)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            WorkbenchTopBar(
                title = stringResource(R.string.library_title),
                subtitle = state.activeApkLabel,
                actions = {
                    IconButton(onClick = { viewModel.syncCatalog() }, enabled = !state.isSyncing) {
                        if (state.isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Sync,
                                contentDescription = stringResource(R.string.action_sync_now)
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val columns = if (maxWidth >= 760.dp) 2 else 1

            Column(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.isOffline) {
                        OfflineModeBanner(onSyncClick = { viewModel.syncCatalog() })
                    }

                    OutlinedTextField(
                        value = state.query,
                        onValueChange = viewModel::onQueryChanged,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(R.string.library_search_hint)) },
                        leadingIcon = {
                            Icon(imageVector = Icons.Outlined.Search, contentDescription = null)
                        },
                        trailingIcon = {
                            if (state.query.isNotEmpty()) {
                                IconButton(onClick = { viewModel.onQueryChanged("") }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Clear,
                                        contentDescription = stringResource(R.string.action_clear)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = MaterialTheme.shapes.small
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            FilterChip(
                                selected = state.selectedCategory == null,
                                onClick = { viewModel.onCategorySelected(null) },
                                label = { Text(stringResource(R.string.library_filter_all)) }
                            )
                        }
                        items(ModificationCategory.entries) { cat ->
                            FilterChip(
                                selected = state.selectedCategory == cat,
                                onClick = {
                                    val next = if (state.selectedCategory == cat) null else cat
                                    viewModel.onCategorySelected(next)
                                },
                                label = { Text(categoryDisplayName(cat)) }
                            )
                        }
                    }

                    if (state.hasActiveApk) {
                        Row {
                            FilterChip(
                                selected = state.compatibleOnly,
                                onClick = { viewModel.onToggleCompatibleOnly() },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.FilterList,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(stringResource(R.string.library_filter_compatible_only)) }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (state.syncError != null) {
                        item(span = { GridItemSpan(columns) }) {
                            ErrorRetryCard(
                                title = stringResource(R.string.library_error_title),
                                message = state.syncError ?: "",
                                onRetry = { viewModel.syncCatalog() }
                            )
                        }
                    }

                    when {
                        state.isSyncing && state.items.isEmpty() -> {
                            items(4) {
                                LoadingSkeletonCard()
                            }
                        }
                        state.items.isEmpty() -> {
                            item(span = { GridItemSpan(columns) }) {
                                EmptyStateCard(
                                    icon = Icons.Outlined.SearchOff,
                                    title = stringResource(R.string.library_empty_title),
                                    body = stringResource(R.string.library_empty_body),
                                    actionLabel = if (state.query.isNotEmpty() || state.selectedCategory != null) {
                                        stringResource(R.string.action_clear)
                                    } else {
                                        stringResource(R.string.action_sync_now)
                                    },
                                    onAction = {
                                        if (state.query.isNotEmpty() || state.selectedCategory != null) {
                                            viewModel.onQueryChanged("")
                                            viewModel.onCategorySelected(null)
                                        } else {
                                            viewModel.syncCatalog()
                                        }
                                    }
                                )
                            }
                        }
                        else -> {
                            items(state.items, key = { it.item.metadata.id }) { mod ->
                                ModificationCard(
                                    item = mod.item,
                                    compatibilityStatus = mod.compatibility,
                                    onClick = { onOpenModificationDetails(mod.item.metadata.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

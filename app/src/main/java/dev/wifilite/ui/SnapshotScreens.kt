package dev.wifilite.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.wifilite.EnvironmentSnapshot
import dev.wifilite.presentation.EnvironmentResult
import dev.wifilite.presentation.EnvironmentSource
import dev.wifilite.presentation.NetworkItem
import dev.wifilite.presentation.SnapshotDetailState
import dev.wifilite.presentation.SnapshotLibraryState
import dev.wifilite.presentation.SnapshotQueryState
import dev.wifilite.presentation.WifiAction
import dev.wifilite.presentation.WifiEnvironment

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SnapshotLibraryScreen(
    state: SnapshotLibraryState,
    onAction: (WifiAction) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = state,
        contentKey = { it::class },
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(220)) },
        modifier = modifier.fillMaxSize(),
        label = "snapshot-library-state"
    ) { current ->
        when (current) {
            SnapshotLibraryState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ContainedLoadingIndicator(Modifier.size(60.dp))
            }
            is SnapshotLibraryState.Ready -> SnapshotList(current.items, onAction)
            is SnapshotLibraryState.Writing -> SnapshotList(current.items, onAction, writing = true)
            is SnapshotLibraryState.Failure -> SnapshotList(
                current.retained,
                onAction,
                failure = current.reason
            )
        }
    }
}

@Composable
private fun SnapshotList(
    snapshots: List<EnvironmentSnapshot>,
    onAction: (WifiAction) -> Unit,
    writing: Boolean = false,
    failure: String? = null
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (writing) item("writing") {
            LinearWavyProgressIndicator(Modifier.fillMaxWidth())
        }
        if (failure != null) item("failure") {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.errorContainer) {
                Row(
                    Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(failure, Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer)
                    TextButton(onClick = { onAction(WifiAction.ReloadSnapshots) }) { Text("重试") }
                }
            }
        }
        if (snapshots.isEmpty() && !writing) item("empty") {
            Column(
                Modifier.fillParentMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Outlined.History,
                    null,
                    Modifier.size(90.dp),
                    tint = MaterialTheme.colorScheme.outlineVariant
                )
                Text(
                    "还没有快照",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Text(
                    "在附近网络的查询结果中保存环境",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
        items(snapshots, key = { it.id }) { snapshot ->
            SnapshotCard(snapshot, writing, onAction, Modifier.animateItem())
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SnapshotCard(
    snapshot: EnvironmentSnapshot,
    writing: Boolean,
    onAction: (WifiAction) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth().clickable(enabled = !writing) {
            onAction(WifiAction.OpenSnapshot(snapshot.id))
        },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconChip(
                Icons.Outlined.Place,
                MaterialTheme.colorScheme.secondaryContainer,
                MaterialTheme.colorScheme.onSecondaryContainer
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    snapshot.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MetaBadge("${snapshot.networks.size} 个网络")
                    MetaBadge(
                        formatTimestamp(snapshot.capturedAt),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            SnapshotActionsMenu(snapshot, onAction, enabled = !writing)
        }
    }
}

@Composable
internal fun SnapshotActionsMenu(
    snapshot: EnvironmentSnapshot,
    onAction: (WifiAction) -> Unit,
    enabled: Boolean = true
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        AppIconButton(
            Icons.Outlined.MoreVert,
            "快照操作",
            { expanded = true },
            enabled = enabled
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("重命名") },
                leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, null) },
                onClick = {
                    expanded = false
                    onAction(WifiAction.RequestSnapshotRename(snapshot.id))
                }
            )
            DropdownMenuItem(
                text = { Text("导出 JSON") },
                leadingIcon = { Icon(Icons.Outlined.FileDownload, null) },
                onClick = {
                    expanded = false
                    onAction(WifiAction.ExportSnapshot(snapshot.id))
                }
            )
            DropdownMenuItem(
                text = { Text("删除", color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                onClick = {
                    expanded = false
                    onAction(WifiAction.RequestSnapshotDelete(snapshot.id))
                }
            )
        }
    }
}

@Composable
internal fun SnapshotDetailScreen(
    state: SnapshotDetailState,
    onAction: (WifiAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val snapshot = state.snapshot
    val base = snapshotResult(snapshot)
    AnimatedContent(
        targetState = state.query,
        contentKey = {
            when (it) {
                SnapshotQueryState.Idle -> "result"
                is SnapshotQueryState.Querying -> if (it.previous == null) "result" else "result"
                is SnapshotQueryState.Results -> "result"
                is SnapshotQueryState.Failure -> "result"
                is SnapshotQueryState.Blocked -> "blocked"
            }
        },
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(220)) },
        modifier = modifier.fillMaxSize(),
        label = "snapshot-query-state"
    ) { query ->
        when (query) {
            SnapshotQueryState.Idle -> SnapshotResults(snapshot, base, onAction, queried = false)
            is SnapshotQueryState.Blocked -> RequirementScreen(
                query.requirements,
                onResolve = { onAction(WifiAction.ResolveRequirement(it)) },
                onCancel = { onAction(WifiAction.CancelOperation) }
            )
            is SnapshotQueryState.Querying -> SnapshotResults(
                snapshot,
                query.previous ?: base,
                onAction,
                queried = query.previous != null,
                refreshing = true
            )
            is SnapshotQueryState.Results -> SnapshotResults(snapshot, query.result, onAction, queried = true)
            is SnapshotQueryState.Failure -> SnapshotResults(
                snapshot,
                query.previous ?: base,
                onAction,
                queried = query.previous != null,
                failure = query.reason
            )
        }
    }
}

@Composable
private fun SnapshotResults(
    snapshot: EnvironmentSnapshot,
    result: EnvironmentResult,
    onAction: (WifiAction) -> Unit,
    queried: Boolean,
    refreshing: Boolean = false,
    failure: String? = null
) {
    NetworkResultsList(
        result = result,
        refreshing = refreshing,
        failure = failure,
        showFilters = queried,
        onFilter = { onAction(WifiAction.SetSnapshotFilter(it)) },
        onFetchPasswords = { item ->
            if (queried) {
                onAction(
                    WifiAction.FetchPasswords(
                        EnvironmentSource.Snapshot(snapshot.id, snapshot.name),
                        item.network.bssid
                    )
                )
            }
        },
        header = {
            FeatureCard(
                title = "保存的环境",
                trailing = {
                    AppIconButton(
                        Icons.Outlined.Info,
                        "快照详情",
                        { onAction(WifiAction.ShowEnvironmentDetails(snapshot.name, result.environment)) }
                    )
                }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        if (queried) "${result.sharedCount} 个可用" else "${snapshot.networks.size} 个网络",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "保存于 ${formatTimestamp(snapshot.capturedAt)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        if (queried) "已使用保存的定位和网络重新查询" else "使用保存的定位和网络查询共享状态",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(
                        onClick = { onAction(WifiAction.QueryOpenSnapshot) },
                        enabled = !refreshing
                    ) {
                        Icon(Icons.Outlined.Refresh, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text(if (queried) "重新查询" else "查询共享状态")
                    }
                }
            }
        }
    )
}

private fun snapshotResult(snapshot: EnvironmentSnapshot): EnvironmentResult {
    val environment = WifiEnvironment(snapshot.location, snapshot.capturedAt, snapshot.networks)
    return EnvironmentResult(environment, snapshot.networks.map { NetworkItem(it) })
}

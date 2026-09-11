package dev.wifilite.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.wifilite.presentation.EnvironmentResult
import dev.wifilite.presentation.EnvironmentSource
import dev.wifilite.presentation.NearbyState
import dev.wifilite.presentation.OperationStage
import dev.wifilite.presentation.WifiAction
import dev.wifilite.Requirement

@Composable
internal fun NearbyScreen(
    state: NearbyState,
    requirements: List<Requirement>,
    onAction: (WifiAction) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = requirements to state,
        modifier = modifier.fillMaxSize(),
        contentKey = { (missing, nearby) -> missing.firstOrNull() ?: nearby::class },
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(220)) },
        label = "nearby-state"
    ) { (missing, current) ->
        if (missing.isNotEmpty()) {
            ScanRequirementScreen(
                requirements = missing,
                onResolve = { onAction(WifiAction.ResolveRequirement(it)) }
            )
            return@AnimatedContent
        }
        when (current) {
            NearbyState.Idle -> NearbyIdle(onAction)
            is NearbyState.Blocked -> RequirementScreen(
                current.requirements,
                onResolve = { onAction(WifiAction.ResolveRequirement(it)) },
                onCancel = { onAction(WifiAction.CancelOperation) }
            )
            is NearbyState.Scanning -> StageScreen(
                Icons.Outlined.WifiFind,
                "正在扫描并获取位置",
                "同时等待 Wi-Fi 扫描结果和当前位置",
                onCancel = { onAction(WifiAction.CancelOperation) }
            )
            is NearbyState.Locating -> StageScreen(
                Icons.Outlined.LocationOn,
                "正在确认当前位置",
                "已发现 ${current.networkCount} 个网络",
                onCancel = { onAction(WifiAction.CancelOperation) }
            )
            is NearbyState.Querying -> {
                current.previous?.let {
                    LiveResults(it, onAction, refreshing = true)
                } ?: StageScreen(
                    Icons.Outlined.Refresh,
                    "正在查询共享状态",
                    "正在检查 ${current.environment.networks.size} 个网络",
                    onCancel = { onAction(WifiAction.CancelOperation) }
                )
            }
            is NearbyState.Results -> LiveResults(current.result, onAction)
            is NearbyState.Failure -> {
                current.previous?.let {
                    LiveResults(it, onAction, failure = current.reason)
                } ?: FailureScreen(
                    title = when (current.stage) {
                        OperationStage.SCANNING -> "扫描未完成"
                        OperationStage.LOCATING -> "无法取得位置"
                        OperationStage.QUERYING -> "查询未完成"
                    },
                    reason = current.reason,
                    onRetry = { onAction(WifiAction.Scan) }
                )
            }
        }
    }
}

@Composable
private fun NearbyIdle(onAction: (WifiAction) -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Outlined.Wifi,
            null,
            Modifier.size(90.dp),
            tint = MaterialTheme.colorScheme.outlineVariant
        )
        Text(
            "查找附近可连接的 Wi-Fi",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 24.dp)
        )
        Text(
            "扫描时会同时取得当前位置，完成后自动查询共享状态",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp)
        )
        Button(onClick = { onAction(WifiAction.Scan) }) {
            Icon(Icons.Outlined.WifiFind, null)
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text("开始扫描")
        }
    }
}

@Composable
private fun LiveResults(
    result: EnvironmentResult,
    onAction: (WifiAction) -> Unit,
    refreshing: Boolean = false,
    failure: String? = null
) {
    NetworkResultsList(
        result = result,
        refreshing = refreshing,
        failure = failure,
        onFilter = { onAction(WifiAction.SetLiveFilter(it)) },
        onFetchPasswords = {
            onAction(WifiAction.FetchPasswords(EnvironmentSource.Live, it.network.bssid))
        },
        header = {
            FeatureCard(
                title = "实时环境",
                trailing = {
                    AppIconButton(
                        Icons.Outlined.Info,
                        "环境详情",
                        { onAction(WifiAction.ShowEnvironmentDetails("实时环境", result.environment)) }
                    )
                }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        "${result.sharedCount} 个可用",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "共 ${result.items.size} 个网络 · ${formatTimestamp(result.environment.capturedAt)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilledTonalButton(
                        onClick = { onAction(WifiAction.Scan) },
                        enabled = !refreshing
                    ) {
                        Icon(Icons.Outlined.WifiFind, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text("重新扫描")
                    }
                    Spacer(Modifier.weight(1f))
                    AppIconButton(
                        Icons.Outlined.Refresh,
                        "刷新共享状态",
                        { onAction(WifiAction.RefreshLiveStatus) },
                        enabled = !refreshing && result.items.isNotEmpty()
                    )
                    AppIconButton(
                        Icons.Outlined.Save,
                        "保存快照",
                        { onAction(WifiAction.OpenSaveSnapshot) },
                        enabled = !refreshing && result.items.isNotEmpty()
                    )
                }
            }
        }
    )
}

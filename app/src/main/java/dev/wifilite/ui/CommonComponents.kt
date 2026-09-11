package dev.wifilite.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SignalWifi0Bar
import androidx.compose.material.icons.outlined.SignalWifi4Bar
import androidx.compose.material.icons.outlined.SignalWifiStatusbarConnectedNoInternet4
import androidx.compose.material.icons.outlined.SignalWifiStatusbarNull
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.wifilite.Requirement
import dev.wifilite.presentation.EnvironmentResult
import dev.wifilite.presentation.NetworkFilter
import dev.wifilite.presentation.NetworkItem

internal data class RequirementCopy(val title: String, val supporting: String, val action: String)

internal fun requirementCopy(requirement: Requirement): RequirementCopy = when (requirement) {
    Requirement.PRECISE_LOCATION -> RequirementCopy("允许精确位置", "扫描 Wi-Fi 和读取当前位置需要此权限", "授予权限")
    Requirement.NEARBY_DEVICES -> RequirementCopy("允许附近设备", "Android 13 及以上连接 Wi-Fi 需要此权限", "授予权限")
    Requirement.LOCATION_SERVICE -> RequirementCopy("开启定位服务", "系统开启定位后才能返回 Wi-Fi 扫描结果", "去开启")
    Requirement.WIFI -> RequirementCopy("开启 Wi-Fi", "扫描和系统连接请求需要 Wi-Fi", "去开启")
    Requirement.INTERNET -> RequirementCopy("连接互联网", "查询共享状态和获取密码需要网络", "网络设置")
}

@Composable
internal fun ScanRequirementScreen(
    requirements: List<Requirement>,
    onResolve: (Requirement) -> Unit,
    modifier: Modifier = Modifier
) {
    val current = requirements.firstOrNull() ?: return
    val copy = requirementCopy(current)
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        FeatureCard(copy.title, Modifier.padding(24.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Outlined.Settings,
                    null,
                    Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    copy.supporting,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 20.dp)
                )
                Button(
                    onClick = { onResolve(current) },
                    modifier = Modifier.padding(top = 20.dp)
                ) {
                    Text(copy.action)
                }
                Text(
                    if (requirements.size > 1) {
                        "完成后继续下一项，还需 ${requirements.size - 1} 项"
                    } else {
                        "完成后即可开始扫描"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 16.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RequirementScreen(
    requirements: List<Requirement>,
    onResolve: (Requirement) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val current = requirements.firstOrNull() ?: return
    val copy = requirementCopy(current)
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        FeatureCard(copy.title, Modifier.padding(24.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Outlined.Settings, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
                Text(
                    copy.supporting,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 20.dp)
                )
                Button(onClick = { onResolve(current) }, modifier = Modifier.padding(top = 20.dp)) {
                    Text(copy.action)
                }
                if (requirements.size > 1) {
                    Text(
                        "还需完成 ${requirements.size - 1} 项",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 16.dp)
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 6.dp)
                    ) {
                        requirements.drop(1).forEach {
                            FilterChip(
                                selected = false,
                                onClick = { onResolve(it) },
                                label = { Text(requirementCopy(it).title) }
                            )
                        }
                    }
                }
                TextButton(onClick = onCancel, modifier = Modifier.padding(top = 4.dp)) { Text("取消操作") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun StageScreen(
    icon: ImageVector,
    title: String,
    supporting: String,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ContainedLoadingIndicator(Modifier.size(60.dp))
            Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Text(
                supporting,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            TextButton(onClick = onCancel) { Text("取消") }
        }
    }
}

@Composable
internal fun FailureScreen(
    title: String,
    reason: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Outlined.ErrorOutline, null, Modifier.size(80.dp), tint = MaterialTheme.colorScheme.error)
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 28.dp)
            )
            Text(
                reason,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp)
            )
            Button(onClick = onRetry, modifier = Modifier.padding(top = 24.dp)) {
                Icon(Icons.Outlined.Refresh, null)
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text("重试")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NetworkResultsList(
    result: EnvironmentResult,
    header: @Composable () -> Unit,
    onFilter: (NetworkFilter) -> Unit,
    onFetchPasswords: (NetworkItem) -> Unit,
    modifier: Modifier = Modifier,
    refreshing: Boolean = false,
    failure: String? = null,
    showFilters: Boolean = true
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item("header") { header() }
        item("progress") {
            Box(Modifier.fillMaxWidth().height(8.dp), contentAlignment = Alignment.Center) {
                if (refreshing) LinearWavyProgressIndicator(Modifier.fillMaxWidth().height(8.dp))
            }
        }
        if (failure != null) item("failure") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.ErrorOutline, null)
                    Text(failure, Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
        }
        if (showFilters) item("filters") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = result.filter == NetworkFilter.ALL,
                    onClick = { onFilter(NetworkFilter.ALL) },
                    label = { Text("全部 ${result.items.size}") }
                )
                FilterChip(
                    selected = result.filter == NetworkFilter.SHARED,
                    onClick = { onFilter(NetworkFilter.SHARED) },
                    label = { Text("有共享 ${result.sharedCount}") },
                    leadingIcon = if (result.filter == NetworkFilter.SHARED) {
                        { Icon(Icons.Outlined.CheckCircle, null, Modifier.size(18.dp)) }
                    } else null
                )
            }
        }
        if (result.visibleItems.isEmpty()) item("empty") {
            Column(
                Modifier.fillParentMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Outlined.SignalWifiStatusbarNull,
                    null,
                    Modifier.size(90.dp),
                    tint = MaterialTheme.colorScheme.outlineVariant
                )
                Text(
                    if (result.items.isEmpty()) "没有发现 Wi-Fi" else "没有共享密码的网络",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
        items(result.visibleItems, key = { it.network.bssid }) { item ->
            NetworkListItem(item, onFetchPasswords, Modifier.animateItem())
        }
    }
}

@Composable
private fun NetworkListItem(
    item: NetworkItem,
    onFetchPasswords: (NetworkItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val shared = item.hasSharedPassword == true
    val targetColor = if (shared) MaterialTheme.colorScheme.tertiaryContainer else Color.Transparent
    val container by animateColorAsState(targetColor, tween(220), label = "network-container")
    val contentColor = if (shared) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(container)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(signalIcon(item.network.level), null, tint = contentColor, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                item.network.ssid,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = contentColor
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MetaBadge(securityLabel(item.network.capabilities))
                MetaBadge("${item.network.level} dBm")
                MetaBadge(
                    when (item.hasSharedPassword) {
                        true -> "有共享密码"
                        false -> "无共享密码"
                        null -> "尚未查询"
                    },
                    containerColor = if (shared) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = if (shared) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                item.network.bssid,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.72f)
            )
        }
        AnimatedContent(
            targetState = shared,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(220)) },
            label = "password-action"
        ) { visible ->
            if (visible) {
                Button(
                    onClick = { onFetchPasswords(item) },
                    contentPadding = PaddingValues(horizontal = 16.dp)
                ) {
                    Icon(Icons.Outlined.Key, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text("密码")
                }
            }
        }
    }
}

private fun signalIcon(level: Int): ImageVector = when {
    level >= -55 -> Icons.Outlined.SignalWifi4Bar
    level >= -70 -> Icons.Outlined.SignalWifiStatusbarConnectedNoInternet4
    else -> Icons.Outlined.SignalWifi0Bar
}

private fun securityLabel(capabilities: String): String = when {
    capabilities.contains("SAE", true) -> "WPA3"
    capabilities.contains("WPA", true) || capabilities.contains("PSK", true) -> "WPA/WPA2"
    capabilities.contains("WEP", true) -> "WEP"
    else -> "开放网络"
}

package dev.wifilite.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.wifilite.presentation.ConnectionState
import dev.wifilite.presentation.PasswordSelection
import dev.wifilite.presentation.WifiAction

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ConnectionSheet(state: ConnectionState, onAction: (WifiAction) -> Unit) {
    if (state == ConnectionState.Idle) return
    ModalBottomSheet(
        onDismissRequest = { onAction(WifiAction.DismissConnection) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        AnimatedContent(
            targetState = state,
            contentKey = { it::class },
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(220)) },
            label = "connection-state",
            modifier = Modifier.fillMaxWidth()
        ) { current ->
            ConnectionSheetContent(current, onAction)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ConnectionSheetContent(state: ConnectionState, onAction: (WifiAction) -> Unit) {
    Column(
        Modifier.fillMaxWidth().heightIn(max = 720.dp).navigationBarsPadding()
            .padding(horizontal = 20.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        when (state) {
            ConnectionState.Idle -> Unit
            is ConnectionState.FetchingPasswords -> {
                SheetTitle("正在获取密码", state.request.network.ssid)
                Box(Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                    ContainedLoadingIndicator(Modifier.size(60.dp))
                }
                SheetEndAction("取消") { onAction(WifiAction.DismissConnection) }
            }
            is ConnectionState.Blocked -> {
                SheetTitle(
                    if (state.selection == null) "获取密码前需要完成设置" else "连接前需要完成设置",
                    state.request.network.ssid
                )
                state.requirements.firstOrNull()?.let { requirement ->
                    val copy = requirementCopy(requirement)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                IconChip(
                                    Icons.Outlined.Settings,
                                    MaterialTheme.colorScheme.secondaryContainer,
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(copy.title, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        copy.supporting,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Button(onClick = { onAction(WifiAction.ResolveRequirement(requirement)) }) {
                                Text(copy.action)
                            }
                        }
                    }
                }
                state.selection?.let { PasswordList(it, selectable = false, onAction) }
                SheetEndAction("取消") { onAction(WifiAction.DismissConnection) }
            }
            is ConnectionState.ChoosingPassword -> {
                SheetTitle("选择用于连接的密码", state.selection.request.network.ssid)
                PasswordList(state.selection, selectable = true, onAction)
                Button(
                    onClick = { onAction(WifiAction.ConnectSelectedPassword) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Key, null)
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text("使用所选密码连接")
                }
            }
            is ConnectionState.AwaitingSystem -> {
                SheetTitle("等待系统确认", state.selection.request.network.ssid)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        "请在 Android 弹窗中确认本次网络连接。",
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.fillMaxWidth().padding(16.dp)
                    )
                }
                PasswordList(state.selection, selectable = false, onAction)
                SheetEndAction("取消请求") { onAction(WifiAction.DismissConnection) }
            }
            is ConnectionState.Connected -> {
                SheetTitle("已连接", state.selection.request.network.ssid)
                Icon(
                    Icons.Outlined.CheckCircle,
                    null,
                    Modifier.size(64.dp).align(Alignment.CenterHorizontally),
                    tint = MaterialTheme.colorScheme.primary
                )
                PasswordList(state.selection, selectable = false, onAction)
                FilledTonalButton(
                    onClick = { onAction(WifiAction.DismissConnection) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("完成") }
            }
            is ConnectionState.Failed -> {
                SheetTitle("连接未完成", state.request.network.ssid)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.ErrorOutline, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        Text(state.reason, Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
                state.selection?.let { PasswordList(it, selectable = false, onAction) }
                if (state.selection != null) {
                    Button(
                        onClick = { onAction(WifiAction.ReturnToPasswordSelection) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("换一个密码") }
                }
                FilledTonalButton(
                    onClick = { onAction(WifiAction.RetryPasswordFetch) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("重新获取密码") }
                SheetEndAction("关闭") { onAction(WifiAction.DismissConnection) }
            }
        }
    }
}

@Composable
private fun SheetTitle(title: String, ssid: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(ssid, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PasswordList(
    selection: PasswordSelection,
    selectable: Boolean,
    onAction: (WifiAction) -> Unit
) {
    Text(
        "服务器返回 ${selection.candidates.size} 个密码",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold
    )
    LazyColumn(
        Modifier.fillMaxWidth().heightIn(max = 360.dp).selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        itemsIndexed(selection.candidates) { index, candidate ->
            val selected = index == selection.selectedIndex
            val targetColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            }
            val containerColor by animateColorAsState(targetColor, tween(220), label = "password-container")
            Surface(
                modifier = Modifier.fillMaxWidth().selectable(
                    selected = selected,
                    enabled = selectable,
                    role = Role.RadioButton,
                    onClick = { onAction(WifiAction.SelectPassword(index)) }
                ),
                shape = RoundedCornerShape(if (selected) 16.dp else 12.dp),
                color = containerColor
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selected, onClick = null, enabled = selectable)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(
                            "密码 ${index + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SelectionContainer {
                            Text(
                                candidate.password,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        candidate.reference?.takeIf { it.isNotBlank() }?.let { reference ->
                            Text(
                                reference,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetEndAction(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(label) }
}

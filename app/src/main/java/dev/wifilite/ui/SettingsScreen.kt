package dev.wifilite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.wifilite.presentation.AppUiState
import dev.wifilite.presentation.WifiAction

internal const val UserAgreementUrl = "https://static.ttwifi.net/wnys/policy_wikey_jisu.html"
internal const val PrivacyPolicyUrl = "https://static.ttwifi.net/wnys/i/privacy.html"
internal const val ProjectSourceUrl = "https://github.com/"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(
    state: AppUiState,
    onAction: (WifiAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        "设置",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                scrollBehavior = scrollBehavior
            )
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(
                start = 0.dp,
                top = padding.calculateTopPadding(),
                end = 0.dp,
                bottom = padding.calculateBottomPadding() + 24.dp
            )
        ) {
            SettingsGroupTitle("身份")
            SettingsGroup(
                listOf {
                    SettingsItem(
                        icon = Icons.Outlined.PersonOutline,
                        title = "用户标识",
                        description = state.identity,
                        iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        iconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        onClick = { onAction(WifiAction.OpenIdentityEditor) }
                    )
                }
            )

            SettingsGroupTitle("网络查询")
            SettingsGroup(
                listOf {
                    SettingsItem(
                        icon = Icons.Outlined.LocationOff,
                        title = "不使用真实位置",
                        description = "请求时生成以北京中心为均值的随机位置；不修改显示与快照",
                        iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        iconContentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        trailing = {
                            Switch(
                                checked = state.useRandomBeijingLocation,
                                onCheckedChange = null
                            )
                        },
                        onClick = {
                            onAction(
                                WifiAction.SetRandomBeijingLocation(!state.useRandomBeijingLocation)
                            )
                        }
                    )
                }
            )

            SettingsGroupTitle("关于")
            SettingsGroup(
                listOf(
                    {
                        SettingsItem(
                            icon = Icons.Outlined.Description,
                            title = "服务协议",
                            description = "查看数据提供方的用户协议",
                            onClick = { onAction(WifiAction.OpenExternalUrl(UserAgreementUrl)) }
                        )
                    },
                    {
                        SettingsItem(
                            icon = Icons.Outlined.PrivacyTip,
                            title = "隐私政策",
                            description = "查看数据提供方的隐私政策",
                            onClick = { onAction(WifiAction.OpenExternalUrl(PrivacyPolicyUrl)) }
                        )
                    },
                    {
                        SettingsItem(
                            icon = Icons.Outlined.Code,
                            title = "项目源码",
                            description = "在 GitHub 官网查看",
                            onClick = { onAction(WifiAction.OpenExternalUrl(ProjectSourceUrl)) }
                        )
                    }
                )
            )
        }
    }
}

@Composable
private fun SettingsGroupTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 32.dp, top = 16.dp, bottom = 4.dp)
    )
}

@Composable
private fun SettingsGroup(items: List<@Composable () -> Unit>) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
        items.forEachIndexed { index, item ->
            val first = index == 0
            val last = index == items.lastIndex
            Column(
                Modifier.padding(top = if (first) 0.dp else 2.dp).clip(
                    RoundedCornerShape(
                        topStart = if (first) 16.dp else 4.dp,
                        topEnd = if (first) 16.dp else 4.dp,
                        bottomStart = if (last) 16.dp else 4.dp,
                        bottomEnd = if (last) 16.dp else 4.dp
                    )
                ).background(MaterialTheme.colorScheme.surfaceBright)
            ) { item() }
        }
    }
}

@Composable
private fun SettingsItem(
    icon: ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit,
    iconContainerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    iconContentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconChip(icon, iconContainerColor, iconContentColor)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (title == "用户标识") 2 else 3,
                overflow = TextOverflow.Ellipsis
            )
        }
        trailing?.invoke()
    }
}

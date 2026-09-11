/*
 * 主要内容：Material3 Expressive 风格的图标按钮下拉菜单。
 * 用途：调用方只传菜单分组和菜单项数据，即可得到带 tooltip 的“更多”菜单按钮。
 */
package dev.wifilite.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.MenuItemShapes
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val CornerLarge = 12.dp
private val CornerMedium = 6.dp
private val CornerSmall = 4.dp
private val CornerAnimSpec = tween<Dp>(durationMillis = 200)

data class ExpressiveMenuGroup(
    val icon: ImageVector? = null,
    val title: String? = null,
    val items: List<ExpressiveMenuItem>,
)

data class ExpressiveMenuItem(
    val title: String,
    val icon: ImageVector? = null,
    val enabled: Boolean = true,
    val checked: Boolean = false,
    val checkedIcon: ImageVector? = null,
    val children: List<ExpressiveMenuGroup> = emptyList(),
    val onClick: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ScrollableDropdownMenuPopup(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.(ScrollState) -> Unit,
) {
    val scrollState = rememberScrollState()

    DropdownMenuPopup(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
    ) {
        // Keep the popup root untouched. The scroll state is applied inside a menu group's
        // Surface, so its shape, border and shadow remain fixed while only the items scroll.
        content(scrollState)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun animatedMenuItemShapes(
    index: Int,
    count: Int,
    groupIndex: Int,
    groupCount: Int,
    checked: Boolean,
): MenuItemShapes {
    val isFirst = index == 0
    val isLast = index == count - 1
    val topCorner by animateDpAsState(
        targetValue = when {
            checked || (isFirst && groupIndex == 0) -> CornerLarge
            isFirst -> CornerMedium
            else -> CornerSmall
        },
        animationSpec = CornerAnimSpec,
        label = "menuItemTopCorner",
    )
    val bottomCorner by animateDpAsState(
        targetValue = when {
            checked || (isLast && groupIndex == groupCount - 1) -> CornerLarge
            isLast -> CornerMedium
            else -> CornerSmall
        },
        animationSpec = CornerAnimSpec,
        label = "menuItemBottomCorner",
    )
    val shape = RoundedCornerShape(
        topStart = topCorner,
        topEnd = topCorner,
        bottomStart = bottomCorner,
        bottomEnd = bottomCorner,
    )
    return MenuItemShapes(shape, selectedShape = shape)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MenuGroups(
    expanded:Boolean,
    onDismissRequest: () -> Unit,
    groups: List<ExpressiveMenuGroup>
) {
    var expandedKeys by remember { mutableStateOf(emptySet<String>()) }
    val groupSource = remember { MutableInteractionSource() }

    ScrollableDropdownMenuPopup(
        expanded = expanded,
        onDismissRequest = {
            onDismissRequest()
            expandedKeys = emptySet()
        },
    ) { scrollState ->
        MenuGroups(
            groups = groups,
            expandedKeys = expandedKeys,
            onExpandedKeysChange = { expandedKeys = it },
            onAction = {
                onDismissRequest()
                expandedKeys = emptySet()
            },
            groupSource = groupSource,
            scrollState = scrollState,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveMenuGroup(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    groups: List<ExpressiveMenuGroup>,
) {
    MenuGroups(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        groups = groups,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MenuGroups(
    groups: List<ExpressiveMenuGroup>,
    expandedKeys: Set<String>,
    onExpandedKeysChange: (Set<String>) -> Unit,
    onAction: () -> Unit,
    groupSource: MutableInteractionSource,
    scrollState: ScrollState,
    path: String = "",
) {
    if (groups.size == 1) {
        MenuGroupsContent(
            groups = groups,
            expandedKeys = expandedKeys,
            onExpandedKeysChange = onExpandedKeysChange,
            onAction = onAction,
            groupSource = groupSource,
            path = path,
            singleGroupScrollState = scrollState,
        )
    } else {
        // Multiple expressive groups are separate elevated surfaces, so they scroll together.
        Column(modifier = Modifier.verticalScroll(scrollState)) {
            MenuGroupsContent(
                groups = groups,
                expandedKeys = expandedKeys,
                onExpandedKeysChange = onExpandedKeysChange,
                onAction = onAction,
                groupSource = groupSource,
                path = path,
                singleGroupScrollState = null,
            )
        }
    }
}

/**
 * Material3 1.5.0-alpha20 renamed the expressive menu group label API.
 * Android and Compose Desktop can therefore expose different names when their
 * Material3 artifacts are not resolved to the same implementation version.
 *
 * Keep the label in commonMain by reproducing the public API's layout using
 * stable Compose primitives instead of calling either version-specific symbol.
 */
@Composable
private fun CompatibleDropdownMenuGroupLabel(
    content: @Composable () -> Unit,
) {
    ProvideTextStyle(MaterialTheme.typography.labelLarge) {
        Box(
            modifier = Modifier
                .sizeIn(
                    minWidth = 112.dp,
                    maxWidth = 280.dp,
                    minHeight = 32.dp,
                )
                .padding(start = 12.dp, end = 4.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MenuGroupsContent(
    groups: List<ExpressiveMenuGroup>,
    expandedKeys: Set<String>,
    onExpandedKeysChange: (Set<String>) -> Unit,
    onAction: () -> Unit,
    groupSource: MutableInteractionSource,
    path: String,
    singleGroupScrollState: ScrollState?,
) {
    val groupCount = groups.size
    groups.forEachIndexed { groupIndex, group ->
        DropdownMenuGroup(
            shapes = MenuDefaults.groupShape(groupIndex, groupCount),
            modifier = singleGroupScrollState
                ?.let { Modifier.verticalScroll(it) }
                ?: Modifier,
            interactionSource = groupSource,
        ) {
            if (group.icon != null || group.title != null) {
                CompatibleDropdownMenuGroupLabel {
                    Row {
                        if (group.icon != null) {
                            Icon(
                                imageVector = group.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.size(4.dp))
                        }
                        if (group.title != null) {
                            Text(
                                text = group.title,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            }

            val itemCount = group.items.size
            group.items.forEachIndexed { itemIndex, item ->
                val itemKey = "$path/$groupIndex/$itemIndex"
                val hasChildren = item.children.any { child -> child.items.isNotEmpty() }
                val isExpanded = itemKey in expandedKeys
                val isChecked = if (hasChildren) isExpanded else item.checked
                val resolvedCheckedIcon = item.checkedIcon ?: item.icon
                Box {
                    DropdownMenuItem(
                        text = { Text(item.title) },
                        enabled = item.enabled,
                        shapes = animatedMenuItemShapes(
                            index = itemIndex,
                            count = itemCount,
                            groupIndex = groupIndex,
                            groupCount = groupCount,
                            checked = isChecked,
                        ),
                        checked = isChecked,
                        onCheckedChange = {
                            if (item.enabled) {
                                if (hasChildren) {
                                    onExpandedKeysChange(
                                        if (isExpanded) expandedKeys - itemKey
                                        else expandedKeys + itemKey,
                                    )
                                } else {
                                    onAction()
                                    item.onClick()
                                }
                            }
                        },
                        leadingIcon = item.icon?.let { icon ->
                            {
                                Icon(
                                    imageVector = icon,
                                    modifier = Modifier.size(MenuDefaults.LeadingIconSize),
                                    contentDescription = null,
                                )
                            }
                        },
                        checkedLeadingIcon = resolvedCheckedIcon?.let { icon ->
                            {
                                Icon(
                                    imageVector = icon,
                                    modifier = Modifier.size(MenuDefaults.LeadingIconSize),
                                    contentDescription = null,
                                )
                            }
                        },
                        trailingContent = when {
                            hasChildren -> {
                                {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        modifier = Modifier.size(MenuDefaults.TrailingIconSize),
                                        contentDescription = null,
                                    )
                                }
                            }

                            isChecked -> {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        modifier = Modifier.size(MenuDefaults.TrailingIconSize),
                                        contentDescription = null,
                                    )
                                }
                            }

                            else -> null
                        },
                    )

                    if (hasChildren) {
                        ScrollableDropdownMenuPopup(
                            expanded = isExpanded,
                            onDismissRequest = {
                                onExpandedKeysChange(expandedKeys - itemKey)
                            },
                        ) { childScrollState ->
                            MenuGroups(
                                groups = item.children,
                                expandedKeys = expandedKeys,
                                onExpandedKeysChange = onExpandedKeysChange,
                                onAction = onAction,
                                groupSource = groupSource,
                                scrollState = childScrollState,
                                path = itemKey,
                            )
                        }
                    }
                }
            }
        }

        if (groupIndex != groupCount - 1) {
            Spacer(Modifier.height(MenuDefaults.GroupSpacing))
        }
    }
}

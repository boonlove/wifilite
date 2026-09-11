package dev.wifilite.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.DialogProperties
import dev.wifilite.Requirement
import dev.wifilite.presentation.AppUiState
import dev.wifilite.presentation.Destination
import dev.wifilite.presentation.OverlayState
import dev.wifilite.presentation.SnapshotDetailState
import dev.wifilite.presentation.SnapshotLibraryState
import dev.wifilite.presentation.WifiAction
import dev.wifilite.presentation.WifiEffect
import kotlinx.coroutines.flow.Flow

private const val PageMotionMillis = 320
private val CollapsedRailBreakpoint = 600.dp
private val ExpandedRailBreakpoint = 840.dp
private val ExpandedRailWidth = 256.dp

private enum class NavigationLayout { BottomBar, CollapsedRail, ExpandedRail }

@Composable
fun WifiApp(
    state: AppUiState,
    effects: Flow<WifiEffect>,
    onAction: (WifiAction) -> Unit,
    onRequirement: (Requirement) -> Unit,
    onOpenUrl: (String) -> Unit,
    onExitApplication: () -> Unit,
    onCreateJsonDocument: (String, String) -> Unit,
    onOpenJsonDocument: () -> Unit
) {
    val snackbar = remember { SnackbarHostState() }
    val stateHolder = rememberSaveableStateHolder()
    val showingSnapshot = state.destination == Destination.SNAPSHOTS && state.snapshotDetail != null

    LaunchedEffect(effects) {
        effects.collect { effect ->
            when (effect) {
                is WifiEffect.ResolveRequirement -> onRequirement(effect.requirement)
                is WifiEffect.ShowSnackbar -> snackbar.showSnackbar(effect.message)
                is WifiEffect.OpenUrl -> onOpenUrl(effect.url)
                WifiEffect.ExitApplication -> onExitApplication()
                is WifiEffect.CreateJsonDocument -> onCreateJsonDocument(
                    effect.suggestedName,
                    effect.content
                )
                WifiEffect.OpenJsonDocument -> onOpenJsonDocument()
            }
        }
    }
    BackHandler(enabled = showingSnapshot) { onAction(WifiAction.CloseSnapshot) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = state.snapshotDetail.takeIf {
                state.destination == Destination.SNAPSHOTS
            },
            contentKey = { detail -> detail?.snapshot?.id ?: "main-navigation" },
            transitionSpec = {
                secondaryPageTransition(initialState != null, targetState != null)
            },
            label = "snapshot-depth",
            modifier = Modifier.fillMaxSize()
        ) { detail ->
            if (detail != null) {
                stateHolder.SaveableStateProvider("snapshot-detail-${detail.snapshot.id}") {
                    SnapshotDetailPage(
                        detail = detail,
                        snapshotLibrary = state.snapshotLibrary,
                        onAction = onAction
                    )
                }
            } else {
                stateHolder.SaveableStateProvider("main-navigation") {
                    MainNavigation(state, onAction)
                }
            }
        }
        val snackbarBottom = if (!showingSnapshot && maxWidth < CollapsedRailBreakpoint) 80.dp else 0.dp
        SnackbarHost(
            snackbar,
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = snackbarBottom)
        )
    }
    AppOverlay(state, onAction)
    ConnectionSheet(state.connection, onAction)
    if (!state.termsAccepted) TermsDialog(onAction)
}

private fun secondaryPageTransition(fromDetail: Boolean, toDetail: Boolean): ContentTransform {
    val movement = tween<IntOffset>(PageMotionMillis, easing = FastOutSlowInEasing)
    val alpha = tween<Float>(PageMotionMillis, easing = FastOutSlowInEasing)
    return if (!fromDetail && toDetail) {
        slideInHorizontally(animationSpec = movement, initialOffsetX = { it }) togetherWith
            (slideOutHorizontally(animationSpec = movement, targetOffsetX = { -it / 2 }) + fadeOut(alpha))
    } else {
        (slideInHorizontally(animationSpec = movement, initialOffsetX = { -it / 2 }) + fadeIn(alpha)) togetherWith
            slideOutHorizontally(animationSpec = movement, targetOffsetX = { it })
    }
}

@Composable
private fun MainNavigation(state: AppUiState, onAction: (WifiAction) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val layout = when {
            maxWidth >= ExpandedRailBreakpoint -> NavigationLayout.ExpandedRail
            maxWidth >= CollapsedRailBreakpoint -> NavigationLayout.CollapsedRail
            else -> NavigationLayout.BottomBar
        }
        val content: @Composable (Modifier) -> Unit = { modifier ->
            AnimatedContent(
                targetState = state.destination,
                transitionSpec = {
                    if (targetState.ordinal > initialState.ordinal) {
                        slideInHorizontally { it } togetherWith slideOutHorizontally { -it }
                    } else {
                        slideInHorizontally { -it } togetherWith slideOutHorizontally { it }
                    }
                },
                label = "main-destination",
                modifier = modifier
            ) { destination -> MainDestinationPage(destination, state, onAction) }
        }

        when (layout) {
            NavigationLayout.BottomBar -> Scaffold(
                contentWindowInsets = WindowInsets(0),
                bottomBar = { BottomNavigation(state.destination, onAction) }
            ) { padding ->
                content(
                    Modifier.fillMaxSize()
                        .padding(bottom = padding.calculateBottomPadding())
                        .consumeWindowInsets(padding)
                )
            }
            NavigationLayout.CollapsedRail -> Row(Modifier.fillMaxSize()) {
                CompactNavigationRail(state.destination, onAction)
                content(Modifier.weight(1f).fillMaxHeight())
            }
            NavigationLayout.ExpandedRail -> Row(Modifier.fillMaxSize()) {
                ExpandedNavigationRail(state.destination, onAction)
                content(Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainDestinationPage(
    destination: Destination,
    state: AppUiState,
    onAction: (WifiAction) -> Unit
) {
    if (destination == Destination.SETTINGS) {
        SettingsScreen(state, onAction)
        return
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (destination == Destination.NEARBY) "附近网络" else "环境快照",
                        fontWeight = FontWeight.SemiBold
                    )
                },
                actions = {
                    if (destination == Destination.SNAPSHOTS) {
                        AppIconButton(
                            Icons.Outlined.FileDownload,
                            "导入JSON快照",
                            { onAction(WifiAction.RequestSnapshotImport) },
                            enabled = state.snapshotLibrary is SnapshotLibraryState.Ready ||
                                state.snapshotLibrary is SnapshotLibraryState.Failure
                        )
                    }
                }
            )
        }
    ) { padding ->
        when (destination) {
            Destination.NEARBY -> NearbyScreen(
                state = state.nearby,
                onAction = onAction,
                modifier = Modifier.padding(padding)
            )
            Destination.SNAPSHOTS -> SnapshotLibraryScreen(
                state.snapshotLibrary,
                onAction,
                Modifier.padding(padding)
            )
            Destination.SETTINGS -> Unit
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SnapshotDetailPage(
    detail: SnapshotDetailState,
    snapshotLibrary: SnapshotLibraryState,
    onAction: (WifiAction) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        detail.snapshot.name,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    AppIconButton(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        "返回",
                        { onAction(WifiAction.CloseSnapshot) },
                        Modifier.size(40.dp)
                    )
                },
                actions = {
                    SnapshotActionsMenu(
                        detail.snapshot,
                        onAction,
                        enabled = snapshotLibrary !is SnapshotLibraryState.Writing
                    )
                }
            )
        }
    ) { padding -> SnapshotDetailScreen(detail, onAction, Modifier.padding(padding)) }
}

@Composable
private fun BottomNavigation(destination: Destination, onAction: (WifiAction) -> Unit) {
    NavigationBar {
        NavigationBarItem(
            selected = destination == Destination.NEARBY,
            onClick = { onAction(WifiAction.Navigate(Destination.NEARBY)) },
            icon = { Icon(if (destination == Destination.NEARBY) Icons.Filled.Wifi else Icons.Outlined.Wifi, null) },
            label = { Text("附近") }
        )
        NavigationBarItem(
            selected = destination == Destination.SNAPSHOTS,
            onClick = { onAction(WifiAction.Navigate(Destination.SNAPSHOTS)) },
            icon = { Icon(if (destination == Destination.SNAPSHOTS) Icons.Filled.History else Icons.Outlined.History, null) },
            label = { Text("快照") }
        )
        NavigationBarItem(
            selected = destination == Destination.SETTINGS,
            onClick = { onAction(WifiAction.Navigate(Destination.SETTINGS)) },
            icon = { Icon(if (destination == Destination.SETTINGS) Icons.Filled.Settings else Icons.Outlined.Settings, null) },
            label = { Text("设置") }
        )
    }
}

@Composable
private fun CompactNavigationRail(destination: Destination, onAction: (WifiAction) -> Unit) {
    NavigationRail(
        modifier = Modifier.fillMaxHeight(),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        windowInsets = WindowInsets.safeDrawing
    ) {
        Spacer(Modifier.weight(1f))
        NavigationRailItem(
            selected = destination == Destination.NEARBY,
            onClick = { onAction(WifiAction.Navigate(Destination.NEARBY)) },
            icon = { Icon(if (destination == Destination.NEARBY) Icons.Filled.Wifi else Icons.Outlined.Wifi, null) },
            label = { Text("附近") }
        )
        Spacer(Modifier.height(4.dp))
        NavigationRailItem(
            selected = destination == Destination.SNAPSHOTS,
            onClick = { onAction(WifiAction.Navigate(Destination.SNAPSHOTS)) },
            icon = { Icon(if (destination == Destination.SNAPSHOTS) Icons.Filled.History else Icons.Outlined.History, null) },
            label = { Text("快照") }
        )
        Spacer(Modifier.height(4.dp))
        NavigationRailItem(
            selected = destination == Destination.SETTINGS,
            onClick = { onAction(WifiAction.Navigate(Destination.SETTINGS)) },
            icon = { Icon(if (destination == Destination.SETTINGS) Icons.Filled.Settings else Icons.Outlined.Settings, null) },
            label = { Text("设置") }
        )
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun ExpandedNavigationRail(destination: Destination, onAction: (WifiAction) -> Unit) {
    Surface(
        modifier = Modifier.width(ExpandedRailWidth).fillMaxHeight(),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            Modifier.fillMaxHeight().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 12.dp),
        ) {
            Text(
                "WiFi Lite",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp)
            )
            ExpandedNavItem("附近网络", Icons.Filled.Wifi, Icons.Outlined.Wifi, destination == Destination.NEARBY) {
                onAction(WifiAction.Navigate(Destination.NEARBY))
            }
            ExpandedNavItem("环境快照", Icons.Filled.History, Icons.Outlined.History, destination == Destination.SNAPSHOTS) {
                onAction(WifiAction.Navigate(Destination.SNAPSHOTS))
            }
            ExpandedNavItem("设置", Icons.Filled.Settings, Icons.Outlined.Settings, destination == Destination.SETTINGS) {
                onAction(WifiAction.Navigate(Destination.SETTINGS))
            }
        }
    }
}

@Composable
private fun ExpandedNavItem(
    label: String,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp).height(56.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(if (selected) selectedIcon else unselectedIcon, null)
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppOverlay(state: AppUiState, onAction: (WifiAction) -> Unit) {
    when (val overlay = state.overlay) {
        null -> Unit
        is OverlayState.EditIdentity -> BasicAlertDialog(
            onDismissRequest = { onAction(WifiAction.DismissOverlay) },
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)
            ) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("用户标识", style = MaterialTheme.typography.headlineSmall)
                    OutlinedTextField(
                        value = overlay.value,
                        onValueChange = { onAction(WifiAction.ChangeIdentityDraft(it)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp)
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { onAction(WifiAction.RandomizeIdentityDraft) }) {
                            Text("随机")
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { onAction(WifiAction.DismissOverlay) }) {
                            Text("取消")
                        }
                        FilledTonalButton(onClick = { onAction(WifiAction.ConfirmIdentityChange) }) {
                            Text("确认")
                        }
                    }
                }
            }
        }
        is OverlayState.RenameSnapshot -> AlertDialog(
            onDismissRequest = { onAction(WifiAction.DismissOverlay) },
            title = { Text("重命名快照") },
            text = {
                OutlinedTextField(
                    value = overlay.value,
                    onValueChange = { onAction(WifiAction.ChangeSnapshotNameDraft(it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("名称") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp)
                )
            },
            confirmButton = {
                FilledTonalButton(
                    enabled = overlay.value.isNotBlank(),
                    onClick = { onAction(WifiAction.ConfirmSnapshotRename) }
                ) { Text("确认") }
            },
            dismissButton = {
                TextButton(onClick = { onAction(WifiAction.DismissOverlay) }) { Text("取消") }
            }
        )
        is OverlayState.SaveSnapshot -> AlertDialog(
            onDismissRequest = { onAction(WifiAction.DismissOverlay) },
            title = { Text("保存环境快照") },
            text = {
                OutlinedTextField(
                    value = overlay.name,
                    onValueChange = { onAction(WifiAction.ChangeSnapshotName(it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("名称") },
                    supportingText = { Text("保存当前位置和 ${overlay.result.items.size} 个网络") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp)
                )
            },
            confirmButton = {
                FilledTonalButton(
                    enabled = overlay.name.isNotBlank(),
                    onClick = { onAction(WifiAction.ConfirmSaveSnapshot) }
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { onAction(WifiAction.DismissOverlay) }) { Text("取消") }
            }
        )
        is OverlayState.ConfirmSnapshotDelete -> AlertDialog(
            onDismissRequest = { onAction(WifiAction.DismissOverlay) },
            title = { Text("删除“${overlay.snapshot.name}”？") },
            text = { Text("删除后无法恢复。") },
            confirmButton = {
                FilledTonalButton(
                    onClick = { onAction(WifiAction.ConfirmSnapshotDelete) },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                ) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { onAction(WifiAction.DismissOverlay) }) { Text("取消") }
            }
        )
        is OverlayState.EnvironmentDetails -> ModalBottomSheet(
            onDismissRequest = { onAction(WifiAction.DismissOverlay) },
            sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            EnvironmentDetailsSheet(
                overlay.title,
                formatTimestamp(overlay.environment.capturedAt),
                "%.6f".format(overlay.environment.location.latitude),
                "%.6f".format(overlay.environment.location.longitude),
                "%.1f m".format(overlay.environment.location.altitude),
                overlay.environment.networks.size
            )
        }
    }
}

@Composable
private fun SheetGroupTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 16.dp, top = 12.dp, bottom = 6.dp)
    )
}

@Composable
private fun EnvironmentDetailsSheet(
    title: String,
    capturedAt: String,
    latitude: String,
    longitude: String,
    altitude: String,
    count: Int
) {
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 24.dp)
    ) {
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)
        )
        SheetGroupTitle("采集信息")
        DetailRow("采集时间", capturedAt, top = true)
        DetailRow("网络数量", "$count 个", bottom = true)
        SheetGroupTitle("位置", Modifier.padding(top = 12.dp))
        DetailRow("纬度", latitude, top = true)
        DetailRow("经度", longitude)
        DetailRow("海拔", altitude, bottom = true)
    }
}

@Composable
private fun DetailRow(label: String, value: String, top: Boolean = false, bottom: Boolean = false) {
    val outer = 16.dp
    val inner = 4.dp
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = if (top) 0.dp else 2.dp),
        shape = RoundedCornerShape(
            topStart = if (top) outer else inner,
            topEnd = if (top) outer else inner,
            bottomStart = if (bottom) outer else inner,
            bottomEnd = if (bottom) outer else inner
        ),
        color = MaterialTheme.colorScheme.surfaceBright
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TermsDialog(onAction: (WifiAction) -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val linkStyles = TextLinkStyles(
        style = SpanStyle(color = primary, textDecoration = TextDecoration.Underline)
    )
    val message = buildAnnotatedString {
        append("本应用非官方“万能钥匙”，在使用本应用时需要遵循数据提供方的")
        withLink(
            LinkAnnotation.Clickable("user-agreement", linkStyles) {
                onAction(WifiAction.OpenExternalUrl(UserAgreementUrl))
            }
        ) { append("用户协议") }
        append("和")
        withLink(
            LinkAnnotation.Clickable("privacy-policy", linkStyles) {
                onAction(WifiAction.OpenExternalUrl(PrivacyPolicyUrl))
            }
        ) { append("隐私政策") }
    }
    BasicAlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)
        ) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("使用前须知", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    )
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { onAction(WifiAction.DeclineTerms) }) {
                        Text("不同意")
                    }
                    FilledTonalButton(onClick = { onAction(WifiAction.AcceptTerms) }) {
                        Text("同意")
                    }
                }
            }
        }
    }
}

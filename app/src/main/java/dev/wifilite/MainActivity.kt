package dev.wifilite

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val model: WifiViewModel by viewModels()
    private val permissionHistory by lazy { getSharedPreferences("permission-requests", MODE_PRIVATE) }
    private var receiverRegistered = false
    private var networkRegistered = false
    private val connectivity by lazy { getSystemService(ConnectivityManager::class.java) }

    private fun refresh() {
        model.systemChanged(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    private val changes = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = refresh()
    }
    private val networkChanges = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { runOnUiThread { refresh() } }
        override fun onLost(network: Network) { runOnUiThread { refresh() } }
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            runOnUiThread { refresh() }
        }
    }
    private val settingsLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh() }
    private val permissionsLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refresh()
        if (it.values.any { granted -> !granted }) model.showNotice("权限尚未开启，待办操作已保留。可再次授权或到应用设置中开启。")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WifiTheme {
                val state by model.state.collectAsStateWithLifecycle()
                WifiApp(state, model, ::resolve)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter().apply {
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(LocationManager.MODE_CHANGED_ACTION)
            addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
        }
        ContextCompat.registerReceiver(this, changes, filter, ContextCompat.RECEIVER_EXPORTED)
        receiverRegistered = true
        runCatching { connectivity.registerDefaultNetworkCallback(networkChanges) }
            .onSuccess { networkRegistered = true }
    }

    override fun onResume() { super.onResume(); model.systemChanged(true) }
    override fun onPause() { model.systemChanged(false); super.onPause() }
    override fun onStop() {
        if (receiverRegistered) { unregisterReceiver(changes); receiverRegistered = false }
        if (networkRegistered) { connectivity.unregisterNetworkCallback(networkChanges); networkRegistered = false }
        super.onStop()
    }

    private fun resolve(requirement: Requirement) {
        if (!model.state.value.waiting) {
            if (model.state.value.sourceSnapshot != null) model.requestQuery() else model.requestScan()
        }
        when (requirement) {
            Requirement.PRECISE_LOCATION, Requirement.NEARBY_DEVICES -> requestPermissions(requirement)
            Requirement.LOCATION_SERVICE -> openSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            Requirement.WIFI -> openSettings(Intent(Settings.Panel.ACTION_WIFI))
            Requirement.INTERNET -> openSettings(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
        }
    }

    private fun requestPermissions(requirement: Requirement) {
        val permissions = if (requirement == Requirement.PRECISE_LOCATION) {
            arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
        } else if (Build.VERSION.SDK_INT >= 33) {
            arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)
        } else return
        val permanentlyDenied = permissions.any {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED &&
                permissionHistory.getBoolean(it, false) && !shouldShowRequestPermissionRationale(it)
        }
        if (permanentlyDenied) {
            openSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        } else {
            permissionHistory.edit().apply { permissions.forEach { putBoolean(it, true) } }.apply()
            permissionsLauncher.launch(permissions)
        }
    }

    private fun openSettings(intent: Intent) {
        runCatching { settingsLauncher.launch(intent) }.onFailure {
            runCatching { settingsLauncher.launch(Intent(Settings.ACTION_SETTINGS)) }
                .onFailure { model.showNotice("无法打开系统设置，请手动开启后返回应用") }
        }
    }
}

@Composable
private fun WifiTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val colors = when {
        Build.VERSION.SDK_INT >= 31 && dark -> dynamicDarkColorScheme(context)
        Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(context)
        dark -> darkColorScheme(primary = Color(0xFF8CD4C1))
        else -> lightColorScheme(primary = Color(0xFF006B58), secondary = Color(0xFF4D635C))
    }
    MaterialTheme(colorScheme = colors, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WifiApp(state: WifiUiState, model: WifiViewModel, resolve: (Requirement) -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    var settings by rememberSaveable { mutableStateOf(false) }
    var resetConfirmation by rememberSaveable { mutableStateOf(false) }
    var saveDialog by rememberSaveable { mutableStateOf(false) }
    var snapshotName by rememberSaveable { mutableStateOf("") }
    var deleteId by rememberSaveable { mutableStateOf<String?>(null) }
    val busy = state.working || state.waiting
    LaunchedEffect(state.notice) {
        state.notice?.let { snackbar.showSnackbar(it); model.clearNotice() }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.page == AppPage.NEARBY) "附近网络" else "快照记录") },
                actions = {
                    IconButton(onClick = { settings = true }) { Icon(Icons.Outlined.Settings, "设置") }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = state.page == AppPage.NEARBY, enabled = !busy,
                    onClick = { model.setPage(AppPage.NEARBY) },
                    icon = { Icon(Icons.Outlined.Wifi, null) }, label = { Text("附近网络") }
                )
                NavigationBarItem(
                    selected = state.page == AppPage.RECORDS, enabled = !busy,
                    onClick = { model.setPage(AppPage.RECORDS) },
                    icon = { Icon(Icons.Outlined.History, null) }, label = { Text("快照记录") }
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        if (state.page == AppPage.NEARBY) {
            NearbyPage(state, model, resolve, onSave = {
                snapshotName = "环境快照 " + formatTime(state.capturedAt)
                saveDialog = true
            }, modifier = Modifier.padding(padding))
        } else {
            RecordsPage(state, model, { deleteId = it }, Modifier.padding(padding))
        }
    }
    if (settings) AlertDialog(
        onDismissRequest = { settings = false },
        icon = { Icon(Icons.Outlined.Settings, null) },
        title = { Text("设置") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("匿名身份", style = MaterialTheme.typography.titleSmall)
                SelectionContainer { Text(state.identity, style = MaterialTheme.typography.bodySmall) }
                Text("首次启动自动生成，保存在本机。重置后下次查询会创建新的匿名会话。")
                OutlinedButton(
                    enabled = !busy,
                    onClick = { settings = false; resetConfirmation = true }
                ) { Text("重置标识") }
                HorizontalDivider()
                Text("快照保存在本机，包含采集时的定位和网络环境。不会保存密码。", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { settings = false }) { Text("完成") } }
    )
    if (resetConfirmation) AlertDialog(
        onDismissRequest = { resetConfirmation = false },
        title = { Text("重置匿名标识？") },
        text = { Text("当前匿名会话将清除，已保存的环境快照会保留。") },
        confirmButton = { TextButton(onClick = { model.resetIdentity(); resetConfirmation = false }) { Text("重置") } },
        dismissButton = { TextButton(onClick = { resetConfirmation = false }) { Text("取消") } }
    )
    if (saveDialog) AlertDialog(
        onDismissRequest = { saveDialog = false },
        title = { Text("保存环境快照") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = snapshotName, onValueChange = { snapshotName = it.take(80) },
                    label = { Text("名称") }, singleLine = true
                )
                Text("保存当前采集的定位和 ${state.rows.size} 个网络，可在快照记录中重新查询。")
            }
        },
        confirmButton = {
            TextButton(enabled = snapshotName.isNotBlank(), onClick = {
                model.saveSnapshot(snapshotName); saveDialog = false
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = { saveDialog = false }) { Text("取消") } }
    )
    deleteId?.let { id ->
        AlertDialog(
            onDismissRequest = { deleteId = null },
            title = { Text("删除这条快照？") },
            text = { Text("删除后无法恢复。") },
            confirmButton = { TextButton(onClick = { model.deleteSnapshot(id); deleteId = null }) { Text("删除") } },
            dismissButton = { TextButton(onClick = { deleteId = null }) { Text("取消") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NearbyPage(
    state: WifiUiState,
    model: WifiViewModel,
    resolve: (Requirement) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier
) {
    var sharedOnly by rememberSaveable { mutableStateOf(false) }
    val busy = state.working || state.waiting
    val missing = if (state.waiting) state.waitingFor else
        state.readiness.missing(liveScan = state.sourceSnapshot == null)
    val visibleRows = if (sharedOnly) state.rows.filter { it.hasSharedPassword == true } else state.rows
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        state.sourceSnapshot?.name ?: "发现身边的 Wi-Fi",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(if (state.sourceSnapshot != null)
                        "快照模式 · 使用保存的定位和网络环境查询。连接仍需设备处于该网络附近。"
                    else "扫描、查看共享状态，再由系统确认连接。")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = model::requestScan, enabled = !busy) {
                            Icon(Icons.Outlined.Wifi, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp)); Text(if (state.rows.isEmpty()) "扫描网络" else "重新扫描")
                        }
                        if (state.location != null && state.rows.isNotEmpty()) OutlinedButton(
                            onClick = model::requestQuery, enabled = !busy
                        ) { Text("重新查询") }
                    }
                }
            }
        }
        if (state.waiting) item {
            Text("完成以下设置后将自动继续", style = MaterialTheme.typography.titleMedium)
        }
        items(missing, key = { "requirement-${it.name}" }) { requirement ->
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Info, null, tint = MaterialTheme.colorScheme.primary)
                        Text(requirement.title, style = MaterialTheme.typography.titleSmall)
                    }
                    Text(requirement.explanation, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { resolve(requirement) }, enabled = !state.working) { Text(requirement.action) }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.working) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (!state.waiting && state.error == null) Text(state.message, style = MaterialTheme.typography.bodyMedium)
                if (busy) TextButton(onClick = model::cancelOperation) { Text("取消操作") }
            }
        }
        state.error?.let { error ->
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("暂时无法完成", style = MaterialTheme.typography.titleSmall)
                        Text(error)
                        TextButton(
                            enabled = !busy,
                            onClick = { if (state.location != null && state.rows.isNotEmpty()) model.requestQuery() else model.requestScan() }
                        ) { Text("重试") }
                    }
                }
            }
        }
        state.connectionMessage?.let { message ->
            item {
                Card { Text(message, Modifier.fillMaxWidth().padding(16.dp)) }
            }
        }
        state.location?.let { location ->
            item {
                OutlinedCard {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("环境信息", style = MaterialTheme.typography.titleSmall)
                        Text(formatTime(state.capturedAt), style = MaterialTheme.typography.bodySmall)
                        Text("纬度 %.6f · 经度 %.6f".format(location.latitude, location.longitude), style = MaterialTheme.typography.bodySmall)
                        Text("${state.rows.size} 个网络", style = MaterialTheme.typography.bodySmall)
                        TextButton(
                            onClick = onSave,
                            enabled = !busy && !state.saving && state.recordsReady && state.rows.isNotEmpty()
                        ) {
                            Icon(Icons.Outlined.BookmarkAdd, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp)); Text("保存快照")
                        }
                    }
                }
            }
        }
        if (state.rows.isNotEmpty()) {
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !sharedOnly, onClick = { sharedOnly = false }, label = { Text("全部 ${state.rows.size}") })
                    FilterChip(selected = sharedOnly, onClick = { sharedOnly = true },
                        label = { Text("有共享 ${state.rows.count { it.hasSharedPassword == true }}") })
                }
            }
            items(visibleRows, key = { it.scanResult.bssid }) { row ->
                NetworkCard(row, !busy) { model.requestConnection(row) }
            }
            if (visibleRows.isEmpty()) item { EmptyContent("暂无共享网络", "可切换到全部网络查看查询状态。") }
        } else if (!busy && state.error == null) item {
            EmptyContent("附近网络会显示在这里", "开启 Wi-Fi 和定位，点击扫描开始。")
        }
    }
}

@Composable
private fun NetworkCard(row: WifiRow, enabled: Boolean, onConnect: () -> Unit) {
    val router = row.scanResult
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Wifi, null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(router.ssid, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(router.bssid, style = MaterialTheme.typography.bodySmall)
                }
                Text("${router.level} dBm", style = MaterialTheme.typography.labelMedium)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    when (row.hasSharedPassword) { true -> "有共享密码"; false -> "暂无共享密码"; null -> "尚未取得共享状态" },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (row.hasSharedPassword == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (row.hasSharedPassword == true) FilledTonalButton(onClick = onConnect, enabled = enabled) { Text("获取并连接") }
            }
        }
    }
}

@Composable
private fun RecordsPage(state: WifiUiState, model: WifiViewModel, onDelete: (String) -> Unit, modifier: Modifier) {
    LazyColumn(
        modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("保存一次环境，稍后使用同一定位和网络列表重新查询。", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (state.saving) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (!state.recordsReady && !state.saving) item {
            OutlinedButton(onClick = model::loadRecords) { Text("重新读取快照") }
        }
        if (state.recordsReady && state.snapshots.isEmpty()) item {
            EmptyContent("还没有快照", "完成扫描和定位后，在附近网络页点击“保存快照”。")
        }
        items(state.snapshots, key = { it.id }) { snapshot ->
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(snapshot.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = { onDelete(snapshot.id) }, enabled = !state.saving) { Icon(Icons.Outlined.DeleteOutline, "删除快照") }
                    }
                    Text(formatTime(snapshot.capturedAt), style = MaterialTheme.typography.bodySmall)
                    Text("${snapshot.networks.size} 个网络 · %.5f, %.5f".format(snapshot.location.latitude, snapshot.location.longitude),
                        style = MaterialTheme.typography.bodySmall)
                    Text(snapshot.networks.take(3).joinToString(" · ") { it.ssid }, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { model.openSnapshot(snapshot) }) { Text("查看环境") }
                        FilledTonalButton(onClick = { model.openSnapshot(snapshot); model.requestQuery() }) { Text("重新查询") }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyContent(title: String, description: String) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(Icons.Outlined.Wifi, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.outline)
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun formatTime(timestamp: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))

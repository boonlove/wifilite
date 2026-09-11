package dev.wifilite

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WifiRow(val scanResult: WifiNetwork, val hasSharedPassword: Boolean? = null)
enum class AppPage { NEARBY, RECORDS }
private sealed interface PendingAction {
    data object Scan : PendingAction
    data object Query : PendingAction
    data class Connect(val bssid: String) : PendingAction
}

data class WifiUiState(
    val identity: String = "",
    val page: AppPage = AppPage.NEARBY,
    val working: Boolean = false,
    val message: String = "扫描附近网络，查看共享状态",
    val error: String? = null,
    val notice: String? = null,
    val readiness: SystemReadiness = SystemReadiness(),
    val waitingFor: List<Requirement> = emptyList(),
    val waiting: Boolean = false,
    val location: GeoPoint? = null,
    val capturedAt: Long = 0,
    val rows: List<WifiRow> = emptyList(),
    val snapshots: List<EnvironmentSnapshot> = emptyList(),
    val recordsReady: Boolean = false,
    val saving: Boolean = false,
    val sourceSnapshot: EnvironmentSnapshot? = null,
    val connectionMessage: String? = null
)

class WifiViewModel(application: Application) : AndroidViewModel(application) {
    private val identities = IdentityStore(application)
    private val protocol = ProtocolClient(application, identities)
    private val scanner = WifiScanner(application)
    private val connector = WifiConnector(application)
    private val storage = SnapshotStore(application)
    private val mutableState = MutableStateFlow(WifiUiState(identity = identities.getOrCreate()))
    val state = mutableState.asStateFlow()
    private var pending: PendingAction? = null
    private var operation: Job? = null
    private var foreground = false
    private var generation = 0

    init { loadRecords() }

    fun loadRecords() {
        if (mutableState.value.saving) return
        mutableState.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                val entries = storage.load()
                mutableState.update { it.copy(snapshots = entries, recordsReady = true) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.update { it.copy(notice = "快照读取失败：${error.message}") }
            } finally { mutableState.update { it.copy(saving = false) } }
        }
    }

    fun systemChanged(resumed: Boolean) {
        foreground = resumed
        mutableState.update { it.copy(readiness = SystemReadiness.read(getApplication())) }
        continuePending()
    }

    fun requestScan() = enqueue(PendingAction.Scan)
    fun requestQuery() {
        if (mutableState.value.location != null) enqueue(PendingAction.Query)
    }
    fun requestConnection(row: WifiRow) = enqueue(PendingAction.Connect(row.scanResult.bssid))

    private fun enqueue(action: PendingAction) {
        if (mutableState.value.working) return
        pending = action
        mutableState.update { it.copy(error = null, readiness = SystemReadiness.read(getApplication())) }
        continuePending()
    }

    private fun continuePending() {
        val action = pending ?: return
        val missing = mutableState.value.readiness.missing(action == PendingAction.Scan, action is PendingAction.Connect)
        mutableState.update { it.copy(waiting = true, waitingFor = missing) }
        if (missing.isNotEmpty() || !foreground || mutableState.value.working) return
        pending = null
        mutableState.update { it.copy(waiting = false, waitingFor = emptyList(), working = true, error = null) }
        operation = viewModelScope.launch {
            try {
                when (action) {
                    PendingAction.Scan -> scanAndQuery()
                    PendingAction.Query -> queryEnvironment()
                    is PendingAction.Connect -> connect(action.bssid)
                }
            } catch (error: TimeoutCancellationException) {
                mutableState.update { it.copy(error = "操作超时，请检查 Wi-Fi 和定位后重试。") }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e("WifiLite", "Operation failed (${error.javaClass.simpleName})")
                mutableState.update { it.copy(error = error.message ?: "操作失败，请重试") }
            } finally {
                mutableState.update { it.copy(working = false) }
                operation = null
                systemChanged(foreground)
            }
        }
    }

    private suspend fun scanAndQuery() {
        connector.release()
        generation++
        mutableState.update { it.copy(page = AppPage.NEARBY, sourceSnapshot = null, rows = emptyList(),
            location = null, capturedAt = 0, connectionMessage = null, message = "正在扫描，等待系统返回结果…") }
        val networks = scanner.scan()
        val scanTime = System.currentTimeMillis()
        mutableState.update { it.copy(rows = networks.map { router -> WifiRow(router) }, message = "正在获取当前位置…") }
        val location = scanner.currentLocation()
        mutableState.update { it.copy(location = location, capturedAt = scanTime) }
        if (networks.isEmpty()) {
            mutableState.update { it.copy(message = "未发现附近网络，请稍后重新扫描") }
        } else queryEnvironment()
    }

    private suspend fun queryEnvironment() {
        val environment = mutableState.value
        val location = environment.location ?: error("没有可用的定位，请重新扫描")
        if (environment.rows.isEmpty()) error("当前环境没有可查询的网络")
        mutableState.update { it.copy(message = "正在查询共享状态…", rows = it.rows.map { row -> row.copy(hasSharedPassword = null) }) }
        val statuses = protocol.queryStatus(environment.rows.map { it.scanResult }, location).associateBy { it.bssid }
        mutableState.update {
            val rows = it.rows.map { row -> row.copy(hasSharedPassword = statuses[row.scanResult.bssid.lowercase()]?.hasPassword) }
            it.copy(rows = rows, message = "${rows.count { row -> row.hasSharedPassword == true }} 个网络有共享密码 · ${rows.size} 个网络")
        }
    }

    private suspend fun connect(bssid: String) {
        val environment = mutableState.value
        val router = environment.rows.firstOrNull { it.scanResult.bssid == bssid } ?: error("网络记录已变化，请重新选择")
        val location = environment.location ?: error("缺少定位记录")
        mutableState.update { it.copy(message = "正在获取密码，随后请求系统连接…") }
        val password = protocol.fetchPassword(router.scanResult, environment.rows.map { it.scanResult }, location)
        if (!foreground) error("请回到应用后再次点击连接")
        val attempt = ++generation
        connector.request(router.scanResult, password) { message ->
            if (generation == attempt) mutableState.update { it.copy(connectionMessage = message) }
        }
        mutableState.update { it.copy(message = "已提交连接请求，请完成系统确认") }
    }

    fun cancelOperation() {
        pending = null
        operation?.cancel()
        mutableState.update { it.copy(waiting = false, waitingFor = emptyList(), message = "操作已取消") }
    }

    fun setPage(page: AppPage) {
        if (mutableState.value.working || mutableState.value.waiting) return
        mutableState.update { it.copy(page = page) }
    }

    fun openSnapshot(snapshot: EnvironmentSnapshot) {
        if (mutableState.value.working || mutableState.value.waiting) return
        generation++
        connector.release()
        mutableState.update { it.copy(page = AppPage.NEARBY, sourceSnapshot = snapshot,
            location = snapshot.location, capturedAt = snapshot.capturedAt,
            rows = snapshot.networks.map { router -> WifiRow(router) },
            error = null, connectionMessage = null,
            message = "已载入快照，点击重新查询获取最新共享状态") }
    }

    fun saveSnapshot(name: String) {
        val current = mutableState.value
        val location = current.location ?: return
        if (current.rows.isEmpty() || current.saving || !current.recordsReady) return
        val snapshot = storage.create(location, current.rows.map { it.scanResult }, current.capturedAt, name.trim().ifEmpty { "环境快照" })
        persist((current.snapshots + snapshot).sortedByDescending { it.capturedAt }, "快照已保存，可在快照记录中重新查询")
    }

    fun deleteSnapshot(id: String) {
        val current = mutableState.value
        if (current.saving || !current.recordsReady) return
        persist(current.snapshots.filterNot { it.id == id }, "快照已删除")
    }

    private fun persist(updated: List<EnvironmentSnapshot>, message: String) {
        mutableState.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                storage.write(updated)
                mutableState.update { it.copy(snapshots = updated, notice = message) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.update { it.copy(notice = "快照保存失败：${error.message}") }
            } finally { mutableState.update { it.copy(saving = false) } }
        }
    }

    fun resetIdentity() {
        if (mutableState.value.working || mutableState.value.waiting) return
        val identity = identities.reset()
        protocol.resetSession()
        mutableState.update { it.copy(identity = identity, rows = it.rows.map { row -> row.copy(hasSharedPassword = null) },
            notice = "标识已重置，下次查询将自动创建匿名会话") }
    }

    fun clearNotice() { mutableState.update { it.copy(notice = null) } }
    fun showNotice(message: String) { mutableState.update { it.copy(notice = message) } }
    override fun onCleared() { generation++; connector.release() }
}

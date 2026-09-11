package dev.wifilite.presentation

import dev.wifilite.EnvironmentSnapshot
import dev.wifilite.GeoPoint
import dev.wifilite.PasswordCandidate
import dev.wifilite.Requirement
import dev.wifilite.WifiNetwork

enum class Destination { NEARBY, SNAPSHOTS, SETTINGS }
enum class NetworkFilter { ALL, SHARED }
enum class OperationStage { SCANNING, LOCATING, QUERYING }

data class WifiEnvironment(
    val location: GeoPoint,
    val capturedAt: Long,
    val networks: List<WifiNetwork>
)

data class NetworkItem(
    val network: WifiNetwork,
    val hasSharedPassword: Boolean? = null
)

data class EnvironmentResult(
    val environment: WifiEnvironment,
    val items: List<NetworkItem>,
    val filter: NetworkFilter = NetworkFilter.ALL
) {
    val sharedCount: Int get() = items.count { it.hasSharedPassword == true }
    val visibleItems: List<NetworkItem>
        get() = items
            .filter { filter == NetworkFilter.ALL || it.hasSharedPassword == true }
            .sortedWith(compareByDescending<NetworkItem> { it.hasSharedPassword == true }
                .thenByDescending { it.network.level })
}

sealed interface NearbyState {
    data object Idle : NearbyState
    data class Blocked(
        val requirements: List<Requirement>,
        val previous: EnvironmentResult? = null
    ) : NearbyState
    data class Scanning(val previous: EnvironmentResult? = null) : NearbyState
    data class Locating(val networkCount: Int, val previous: EnvironmentResult? = null) : NearbyState
    data class Querying(
        val environment: WifiEnvironment,
        val previous: EnvironmentResult? = null
    ) : NearbyState
    data class Results(val result: EnvironmentResult) : NearbyState
    data class Failure(
        val stage: OperationStage,
        val reason: String,
        val previous: EnvironmentResult? = null
    ) : NearbyState
}

sealed interface SnapshotLibraryState {
    data object Loading : SnapshotLibraryState
    data class Ready(val items: List<EnvironmentSnapshot>) : SnapshotLibraryState
    data class Writing(val items: List<EnvironmentSnapshot>) : SnapshotLibraryState
    data class Failure(val reason: String, val retained: List<EnvironmentSnapshot>) : SnapshotLibraryState
}

sealed interface SnapshotQueryState {
    data object Idle : SnapshotQueryState
    data class Blocked(
        val requirements: List<Requirement>,
        val previous: EnvironmentResult? = null
    ) : SnapshotQueryState
    data class Querying(val previous: EnvironmentResult? = null) : SnapshotQueryState
    data class Results(val result: EnvironmentResult) : SnapshotQueryState
    data class Failure(val reason: String, val previous: EnvironmentResult? = null) : SnapshotQueryState
}

data class SnapshotDetailState(
    val snapshot: EnvironmentSnapshot,
    val query: SnapshotQueryState = SnapshotQueryState.Idle
)

sealed interface EnvironmentSource {
    data object Live : EnvironmentSource
    data class Snapshot(val id: String, val name: String) : EnvironmentSource
}

data class NetworkRequestContext(
    val id: String,
    val source: EnvironmentSource,
    val environment: WifiEnvironment,
    val network: WifiNetwork
)

data class PasswordSelection(
    val request: NetworkRequestContext,
    val candidates: List<PasswordCandidate>,
    val selectedIndex: Int = 0
) {
    val selected: PasswordCandidate get() = candidates[selectedIndex]
}

sealed interface ConnectionState {
    data object Idle : ConnectionState
    data class Blocked(
        val request: NetworkRequestContext,
        val requirements: List<Requirement>,
        val selection: PasswordSelection? = null
    ) : ConnectionState
    data class FetchingPasswords(val request: NetworkRequestContext) : ConnectionState
    data class ChoosingPassword(val selection: PasswordSelection) : ConnectionState
    data class AwaitingSystem(val selection: PasswordSelection) : ConnectionState
    data class Connected(val selection: PasswordSelection) : ConnectionState
    data class Failed(
        val request: NetworkRequestContext,
        val reason: String,
        val selection: PasswordSelection? = null
    ) : ConnectionState
}

sealed interface OverlayState {
    data class EditIdentity(val value: String) : OverlayState
    data class RenameSnapshot(val id: String, val value: String) : OverlayState
    data class SaveSnapshot(val result: EnvironmentResult, val name: String) : OverlayState
    data class ConfirmSnapshotDelete(val snapshot: EnvironmentSnapshot) : OverlayState
    data class EnvironmentDetails(val title: String, val environment: WifiEnvironment) : OverlayState
}

data class AppUiState(
    val identity: String,
    val useRandomBeijingLocation: Boolean,
    val termsAccepted: Boolean,
    val scanRequirements: List<Requirement>,
    val destination: Destination = Destination.NEARBY,
    val nearby: NearbyState = NearbyState.Idle,
    val snapshotLibrary: SnapshotLibraryState = SnapshotLibraryState.Loading,
    val snapshotDetail: SnapshotDetailState? = null,
    val connection: ConnectionState = ConnectionState.Idle,
    val overlay: OverlayState? = null
)

sealed interface WifiAction {
    data class Navigate(val destination: Destination) : WifiAction
    data object Scan : WifiAction
    data object RefreshLiveStatus : WifiAction
    data object CancelOperation : WifiAction
    data class ResolveRequirement(val requirement: Requirement) : WifiAction
    data class SetLiveFilter(val filter: NetworkFilter) : WifiAction
    data class SetSnapshotFilter(val filter: NetworkFilter) : WifiAction
    data object ReloadSnapshots : WifiAction
    data class OpenSnapshot(val id: String) : WifiAction
    data object CloseSnapshot : WifiAction
    data object QueryOpenSnapshot : WifiAction
    data class FetchPasswords(val source: EnvironmentSource, val bssid: String) : WifiAction
    data class SelectPassword(val index: Int) : WifiAction
    data object ConnectSelectedPassword : WifiAction
    data object RetryPasswordFetch : WifiAction
    data object ReturnToPasswordSelection : WifiAction
    data object DismissConnection : WifiAction
    data object OpenIdentityEditor : WifiAction
    data class ChangeIdentityDraft(val value: String) : WifiAction
    data object RandomizeIdentityDraft : WifiAction
    data object ConfirmIdentityChange : WifiAction
    data class SetRandomBeijingLocation(val enabled: Boolean) : WifiAction
    data object AcceptTerms : WifiAction
    data object DeclineTerms : WifiAction
    data class OpenExternalUrl(val url: String) : WifiAction
    data object OpenSaveSnapshot : WifiAction
    data class ChangeSnapshotName(val value: String) : WifiAction
    data object ConfirmSaveSnapshot : WifiAction
    data class RequestSnapshotDelete(val id: String) : WifiAction
    data object ConfirmSnapshotDelete : WifiAction
    data class RequestSnapshotRename(val id: String) : WifiAction
    data class ChangeSnapshotNameDraft(val value: String) : WifiAction
    data object ConfirmSnapshotRename : WifiAction
    data class ExportSnapshot(val id: String) : WifiAction
    data object RequestSnapshotImport : WifiAction
    data class ImportSnapshotJson(val content: String) : WifiAction
    data class ShowEnvironmentDetails(val title: String, val environment: WifiEnvironment) : WifiAction
    data object DismissOverlay : WifiAction
}

sealed interface WifiEffect {
    data class ResolveRequirement(val requirement: Requirement) : WifiEffect
    data class ShowSnackbar(val message: String) : WifiEffect
    data class OpenUrl(val url: String) : WifiEffect
    data class CreateJsonDocument(val suggestedName: String, val content: String) : WifiEffect
    data object OpenJsonDocument : WifiEffect
    data object ExitApplication : WifiEffect
}

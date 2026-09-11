package dev.wifilite

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class EnvironmentSnapshot(
    val id: String,
    val capturedAt: Long,
    val location: GeoPoint,
    val networks: List<WifiNetwork>,
    val name: String
)

/** Human-readable JSON observations; no credentials or session material. */
class SnapshotStore(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "environment-snapshots.json"))

    suspend fun load(): List<EnvironmentSnapshot> = withContext(Dispatchers.IO) {
        val bytes = try { file.readFully() } catch (_: java.io.FileNotFoundException) { return@withContext emptyList() }
        val document = JSONObject(bytes.toString(Charsets.UTF_8))
        require(document.getInt("version") == 1) { "快照文件版本不支持" }
        val entries = document.getJSONArray("snapshots")
        List(entries.length()) { index ->
            val entry = entries.getJSONObject(index)
            val position = entry.getJSONObject("location")
            val routers = entry.getJSONArray("networks")
            EnvironmentSnapshot(
                entry.getString("id"), entry.getLong("capturedAt"),
                GeoPoint(position.getDouble("longitude"), position.getDouble("latitude"), position.getDouble("altitude")),
                List(routers.length()) { routerIndex ->
                    val router = routers.getJSONObject(routerIndex)
                    WifiNetwork(
                        ssid = router.getString("ssid"),
                        bssid = router.getString("bssid"),
                        capabilities = router.getString("capabilities"),
                        level = router.getInt("rssi"),
                        frequency = router.getInt("frequency"),
                        timestamp = router.getLong("scanTimestampMicros")
                    )
                }, entry.getString("name")
            )
        }.sortedByDescending { it.capturedAt }
    }

    suspend fun write(snapshots: List<EnvironmentSnapshot>) = withContext(Dispatchers.IO) {
        val entries = JSONArray()
        snapshots.forEach { snapshot ->
            val routers = JSONArray()
            snapshot.networks.forEach { router ->
                routers.put(JSONObject().apply {
                    put("ssid", router.ssid); put("bssid", router.bssid)
                    put("capabilities", router.capabilities); put("rssi", router.level)
                    put("frequency", router.frequency); put("scanTimestampMicros", router.timestamp)
                })
            }
            entries.put(JSONObject().apply {
                put("id", snapshot.id); put("name", snapshot.name); put("capturedAt", snapshot.capturedAt)
                put("location", JSONObject().apply {
                    put("longitude", snapshot.location.longitude); put("latitude", snapshot.location.latitude)
                    put("altitude", snapshot.location.altitude)
                })
                put("networks", routers)
            })
        }
        val stream = file.startWrite()
        try {
            stream.write(JSONObject().put("version", 1).put("snapshots", entries).toString(2).toByteArray())
            file.finishWrite(stream)
        } catch (error: Throwable) {
            file.failWrite(stream)
            throw error
        }
    }

    fun create(location: GeoPoint, networks: List<WifiNetwork>, capturedAt: Long, name: String) =
        EnvironmentSnapshot(UUID.randomUUID().toString(), capturedAt, location, networks.toList(), name)
}

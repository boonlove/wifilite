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
        decode(bytes.toString(Charsets.UTF_8))
    }

    suspend fun write(snapshots: List<EnvironmentSnapshot>) = withContext(Dispatchers.IO) {
        val stream = file.startWrite()
        try {
            stream.write(encode(snapshots).toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
        } catch (error: Throwable) {
            file.failWrite(stream)
            throw error
        }
    }

    fun create(location: GeoPoint, networks: List<WifiNetwork>, capturedAt: Long, name: String) =
        EnvironmentSnapshot(UUID.randomUUID().toString(), capturedAt, location, networks.toList(), name)

    fun encode(snapshot: EnvironmentSnapshot): String = encode(listOf(snapshot))

    fun decode(documentText: String): List<EnvironmentSnapshot> {
        val document = JSONObject(documentText)
        require(document.getInt("version") == 1) { "快照文件版本不支持" }
        val entries = document.getJSONArray("snapshots")
        return List(entries.length()) { index -> parseSnapshot(entries.getJSONObject(index)) }
            .sortedByDescending { it.capturedAt }
    }

    private fun encode(snapshots: List<EnvironmentSnapshot>): String {
        val entries = JSONArray()
        snapshots.forEach { entries.put(snapshotJson(it)) }
        return JSONObject()
            .put("version", 1)
            .put("snapshots", entries)
            .toString(2)
    }

    private fun snapshotJson(snapshot: EnvironmentSnapshot): JSONObject {
        val routers = JSONArray()
        snapshot.networks.forEach { router ->
            routers.put(JSONObject().apply {
                put("ssid", router.ssid)
                put("bssid", router.bssid)
                put("capabilities", router.capabilities)
                put("rssi", router.level)
                put("frequency", router.frequency)
                put("scanTimestampMicros", router.timestamp)
            })
        }
        return JSONObject().apply {
            put("id", snapshot.id)
            put("name", snapshot.name)
            put("capturedAt", snapshot.capturedAt)
            put("location", JSONObject().apply {
                put("longitude", snapshot.location.longitude)
                put("latitude", snapshot.location.latitude)
                put("altitude", snapshot.location.altitude)
            })
            put("networks", routers)
        }
    }

    private fun parseSnapshot(entry: JSONObject): EnvironmentSnapshot {
        val position = entry.getJSONObject("location")
        val longitude = position.getDouble("longitude")
        val latitude = position.getDouble("latitude")
        val altitude = position.getDouble("altitude")
        require(longitude.isFinite() && longitude in -180.0..180.0) { "快照经度无效" }
        require(latitude.isFinite() && latitude in -90.0..90.0) { "快照纬度无效" }
        require(altitude.isFinite()) { "快照海拔无效" }
        val routers = entry.getJSONArray("networks")
        return EnvironmentSnapshot(
            id = entry.getString("id"),
            capturedAt = entry.getLong("capturedAt"),
            location = GeoPoint(longitude, latitude, altitude),
            networks = List(routers.length()) { routerIndex ->
                val router = routers.getJSONObject(routerIndex)
                WifiNetwork(
                    ssid = router.getString("ssid"),
                    bssid = router.getString("bssid"),
                    capabilities = router.getString("capabilities"),
                    level = router.getInt("rssi"),
                    frequency = router.getInt("frequency"),
                    timestamp = router.getLong("scanTimestampMicros")
                )
            },
            name = entry.getString("name")
        )
    }
}

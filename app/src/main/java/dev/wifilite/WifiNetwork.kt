package dev.wifilite

/** Immutable observations shared by live scanning and persisted environment snapshots. */
data class WifiNetwork(
    val ssid: String,
    val bssid: String,
    val capabilities: String,
    val level: Int,
    val frequency: Int,
    val timestamp: Long
)

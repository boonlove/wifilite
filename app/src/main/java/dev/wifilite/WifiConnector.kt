package dev.wifilite

import android.content.Context
import android.net.ConnectivityManager
import android.net.MacAddress
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiNetworkSpecifier

sealed interface ConnectionEvent {
    data object Available : ConnectionEvent
    data object Unavailable : ConnectionEvent
    data object Lost : ConnectionEvent
}

class WifiConnector(context: Context) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private var callback: ConnectivityManager.NetworkCallback? = null

    fun request(network: WifiNetwork, password: String, onEvent: (ConnectionEvent) -> Unit) {
        if (network.capabilities.contains("WEP", true)) {
            error("Android 10 的系统请求网络接口不支持 WEP")
        }
        release()
        val specifier = WifiNetworkSpecifier.Builder()
            .setSsid(network.ssid)
            .setBssid(MacAddress.fromString(network.bssid))
            .apply {
                if (network.capabilities.contains("SAE", true) &&
                    !network.capabilities.contains("PSK", true)) setWpa3Passphrase(password)
                else setWpa2Passphrase(password)
            }
            .build()
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .setNetworkSpecifier(specifier)
            .build()
        val created = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(available: Network) {
                if (callback === this) onEvent(ConnectionEvent.Available)
            }
            override fun onUnavailable() {
                if (callback === this) {
                    callback = null
                    onEvent(ConnectionEvent.Unavailable)
                }
            }
            override fun onLost(lost: Network) {
                if (callback === this) onEvent(ConnectionEvent.Lost)
            }
        }
        callback = created
        try {
            connectivity.requestNetwork(request, created, 60_000)
        } catch (error: Exception) {
            callback = null
            throw error
        }
    }

    fun release() {
        val previous = callback
        callback = null
        previous?.let { runCatching { connectivity.unregisterNetworkCallback(it) } }
    }
}

package dev.wifilite

import android.content.Context
import android.net.ConnectivityManager
import android.net.MacAddress
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiNetworkSpecifier

class WifiConnector(context: Context) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private var callback: ConnectivityManager.NetworkCallback? = null

    fun request(network: WifiNetwork, password: String, onStatus: (String) -> Unit) {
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
                if (callback === this) onStatus("系统已连接 ${network.ssid}")
            }
            override fun onUnavailable() {
                if (callback === this) {
                    callback = null
                    onStatus("未能连接 ${network.ssid}，可能已取消或网络不在附近。可再次点击获取并连接。")
                }
            }
            override fun onLost(lost: Network) {
                if (callback === this) onStatus("与 ${network.ssid} 的连接已断开")
            }
        }
        callback = created
        try {
            onStatus("已请求系统连接 ${network.ssid}，请在系统弹窗中确认")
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

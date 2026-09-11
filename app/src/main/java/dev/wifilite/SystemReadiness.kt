package dev.wifilite

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat

enum class Requirement(val title: String, val explanation: String, val action: String) {
    PRECISE_LOCATION("需要精确位置权限", "扫描附近网络和获取当前位置需要精确位置权限。", "授予权限"),
    NEARBY_DEVICES("需要附近设备权限", "允许 dev.wifilite 请求系统连接 Wi-Fi。", "授予权限"),
    LOCATION_SERVICE("定位服务已关闭", "开启系统定位服务后可以继续扫描和定位。", "开启定位"),
    WIFI("Wi-Fi 已关闭", "开启 Wi-Fi 后可以扫描和连接附近网络。", "开启 Wi-Fi"),
    INTERNET("暂时无法联网", "共享状态和密码查询需要可访问互联网的连接。", "网络设置")
}

data class SystemReadiness(
    val preciseLocation: Boolean = false,
    val nearbyDevices: Boolean = false,
    val locationEnabled: Boolean = false,
    val wifiEnabled: Boolean = false,
    val internetAvailable: Boolean = false
) {
    fun missing(liveScan: Boolean, connecting: Boolean = false): List<Requirement> = buildList {
        if (liveScan || connecting) {
            if (!preciseLocation) add(Requirement.PRECISE_LOCATION)
            if (!nearbyDevices) add(Requirement.NEARBY_DEVICES)
            if (!locationEnabled) add(Requirement.LOCATION_SERVICE)
            if (!wifiEnabled) add(Requirement.WIFI)
        }
        if (!internetAvailable) add(Requirement.INTERNET)
    }

    companion object {
        fun read(context: Context): SystemReadiness {
            fun granted(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
            val connectivity = context.getSystemService(ConnectivityManager::class.java)
            val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
            return SystemReadiness(
                granted(Manifest.permission.ACCESS_FINE_LOCATION),
                Build.VERSION.SDK_INT < 33 || granted(Manifest.permission.NEARBY_WIFI_DEVICES),
                context.getSystemService(LocationManager::class.java).isLocationEnabled,
                context.applicationContext.getSystemService(WifiManager::class.java).isWifiEnabled,
                capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
            )
        }
    }
}

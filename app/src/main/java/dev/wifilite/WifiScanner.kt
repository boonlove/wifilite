package dev.wifilite

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class WifiScanner(private val context: Context) {
    private val wifiManager = context.applicationContext.getSystemService(WifiManager::class.java)
    private val locationManager = context.getSystemService(LocationManager::class.java)

    @SuppressLint("MissingPermission")
    suspend fun scan(): List<WifiNetwork> = withTimeout(30_000) {
        check(wifiManager.isWifiEnabled) { "请开启 Wi-Fi 后继续" }
        check(locationManager.isLocationEnabled) { "请开启定位服务后继续" }
        suspendCancellableCoroutine { continuation ->
            var registered = false
            lateinit var receiver: BroadcastReceiver
            fun unregister() {
                if (registered) {
                    registered = false
                    runCatching { context.unregisterReceiver(receiver) }
                }
            }
            receiver = object : BroadcastReceiver() {
                override fun onReceive(receiverContext: Context?, intent: Intent?) {
                    if (intent?.action != WifiManager.SCAN_RESULTS_AVAILABLE_ACTION || !continuation.isActive) return
                    unregister()
                    if (!intent.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false)) {
                        continuation.resumeWithException(IllegalStateException("系统未更新扫描结果，可能达到扫描频率限制，请稍后重试"))
                        return
                    }
                    try {
                        val results = wifiManager.scanResults
                            .filter { it.SSID.isNotBlank() && it.BSSID.isNotBlank() }
                            .groupBy { it.BSSID.lowercase() }
                            .mapNotNull { (_, entries) -> entries.maxByOrNull { it.level } }
                            .sortedByDescending { it.level }
                            .map { WifiNetwork(it.SSID, it.BSSID.lowercase(), it.capabilities, it.level, it.frequency, it.timestamp) }
                        Log.d(TAG, "scan broadcast updated=true count=${results.size}")
                        continuation.resume(results)
                    } catch (error: Exception) {
                        continuation.resumeWithException(error)
                    }
                }
            }
            try {
                ContextCompat.registerReceiver(context, receiver,
                    IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION), ContextCompat.RECEIVER_EXPORTED)
                registered = true
                continuation.invokeOnCancellation { unregister() }
                val accepted = wifiManager.startScan()
                Log.d(TAG, "startScan accepted=$accepted; waiting for broadcast")
                if (!accepted && continuation.isActive) {
                    unregister()
                    continuation.resumeWithException(IllegalStateException("系统拒绝发起新的 Wi-Fi 扫描，请稍后重试"))
                }
            } catch (error: Exception) {
                unregister()
                if (continuation.isActive) continuation.resumeWithException(error)
            }
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun currentLocation(): GeoPoint {
        check(locationManager.isLocationEnabled) { "请开启系统定位服务后继续" }
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .filter { locationManager.isProviderEnabled(it) }
        check(providers.isNotEmpty()) { "没有可用的定位服务" }
        // Give every provider a bounded chance; cancellation removes outstanding listeners.
        for (provider in providers) {
            val location = withTimeoutOrNull(if (provider == LocationManager.GPS_PROVIDER) 15_000L else 8_000L) {
                requestLocation(provider)
            }
            if (location != null && isRecent(location)) return asPoint(location, "current")
        }
        val recent = providers.mapNotNull { locationManager.getLastKnownLocation(it) }
            .filter(::isRecent).maxByOrNull { it.elapsedRealtimeNanos }
        if (recent != null) return asPoint(recent, "recent-cache")
        error("暂时无法取得近期定位，请到开阔处重试。不会使用过期位置查询。")
    }

    private fun isRecent(location: Location): Boolean {
        val age = (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000L
        return age in 0..120_000L
    }

    private fun asPoint(location: Location, source: String): GeoPoint {
        Log.d(TAG, "location available source=$source provider=${location.provider} accuracy=${location.accuracy}")
        return GeoPoint(location.longitude, location.latitude, if (location.hasAltitude()) location.altitude else 0.0)
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestLocation(provider: String): Location? = suspendCancellableCoroutine { continuation ->
        Log.d(TAG, "requesting location provider=$provider")
        if (Build.VERSION.SDK_INT >= 30) {
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            locationManager.getCurrentLocation(provider, signal, context.mainExecutor) { location: Location? ->
                if (continuation.isActive) continuation.resume(location)
            }
        } else {
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    locationManager.removeUpdates(this)
                    if (continuation.isActive) continuation.resume(location)
                }
                override fun onProviderDisabled(provider: String) {
                    locationManager.removeUpdates(this)
                    if (continuation.isActive) continuation.resume(null)
                }
                override fun onProviderEnabled(provider: String) = Unit
                @Deprecated("Deprecated in Android")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            }
            continuation.invokeOnCancellation { locationManager.removeUpdates(listener) }
            locationManager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
        }
    }

    private companion object { const val TAG = "WifiLite" }
}

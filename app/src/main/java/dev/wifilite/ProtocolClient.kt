package dev.wifilite

import android.content.Context
import android.os.Build
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.util.UUID
import java.util.zip.GZIPInputStream
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

data class GeoPoint(val longitude: Double, val latitude: Double, val altitude: Double)
data class SharedStatus(val bssid: String, val hasPassword: Boolean)
data class PasswordCandidate(val password: String, val reference: String?)

class ApiException(val code: Int, message: String) : Exception("接口 $code：$message")

class IdentityStore(context: Context) {
    private val preferences = context.getSharedPreferences("identity", Context.MODE_PRIVATE)

    fun getOrCreate(): String = preferences.getString(KEY, null) ?: newIdentity().also {
        preferences.edit().putString(KEY, it).apply()
    }

    fun reset(): String = newIdentity().also { preferences.edit().putString(KEY, it).apply() }

    fun set(value: String) {
        preferences.edit().putString(KEY, value).apply()
    }

    fun randomValue(): String = newIdentity()

    private fun newIdentity() = UUID.randomUUID().toString().replace("-", "").lowercase()

    private companion object { const val KEY = "installation_device_id" }
}

class AppSettingsStore(context: Context) {
    private val preferences = context.getSharedPreferences("app-settings", Context.MODE_PRIVATE)

    val termsAccepted: Boolean get() = preferences.getBoolean(KEY_TERMS_ACCEPTED, false)
    val useRandomBeijingLocation: Boolean
        get() = preferences.getBoolean(KEY_RANDOM_BEIJING_LOCATION, false)

    fun setTermsAccepted(value: Boolean) {
        preferences.edit().putBoolean(KEY_TERMS_ACCEPTED, value).apply()
    }

    fun setUseRandomBeijingLocation(value: Boolean) {
        preferences.edit().putBoolean(KEY_RANDOM_BEIJING_LOCATION, value).apply()
    }

    private companion object {
        const val KEY_TERMS_ACCEPTED = "terms_accepted"
        const val KEY_RANDOM_BEIJING_LOCATION = "random_beijing_location"
    }
}

class ProtocolClient(private val context: Context, private val identities: IdentityStore) {
    private data class Session(val token: String, val serverSeed: String, val dhid: String)

    private val random = SecureRandom()
    @Volatile private var session: Session? = null

    fun resetSession() { session = null }

    suspend fun queryStatus(results: List<WifiNetwork>, wgs84: GeoPoint): List<SharedStatus> {
        val active = ensureSession()
        return try {
            queryStatusOnce(active, results, wgs84)
        } catch (error: ApiException) {
            if (error.code != -6) throw error
            Log.w(TAG, "status returned expired token; creating one fresh anonymous session")
            session = null
            queryStatusOnce(ensureSession(), results, wgs84)
        }
    }

    suspend fun fetchPasswords(target: WifiNetwork, nearby: List<WifiNetwork>, wgs84: GeoPoint): List<PasswordCandidate> {
        val active = ensureSession()
        return try {
            fetchPasswordsOnce(active, target, nearby, wgs84)
        } catch (error: ApiException) {
            if (error.code != -6) throw error
            Log.w(TAG, "spotInfo returned expired token; creating one fresh anonymous session")
            session = null
            fetchPasswordsOnce(ensureSession(), target, nearby, wgs84)
        }
    }

    private suspend fun ensureSession(): Session = session ?: login().also { session = it }

    private suspend fun login(): Session {
        Log.d(TAG, "anonymous login start; identity and client seed are local")
        val clientSeed = newSeed()
        val request = JSONObject().apply {
            put("1", deviceInfo())
            put("2", b64(encrypt(clientSeed.toByteArray(Charsets.US_ASCII), EXCHANGE_SEED)))
            put("3", JSONObject().put("1", "1.1.50").put("2", 250926))
            put("30", JSONObject.NULL)
            put("31", makeSv())
        }
        val response = post(TOKEN_PATH, request, EXCHANGE_SEED, null)
        val data = response.getJSONObject("5")
        val tokenCipher = Base64.decode(data.getString("2"), Base64.DEFAULT)
        Log.d(TAG, "anonymous outer response parsed; tokenDataBytes=${tokenCipher.size}")
        val tokenData = JSONObject(decrypt(tokenCipher, clientSeed).toString(Charsets.UTF_8))
        if (data.optInt("6", -1) != 0) error("服务器未返回匿名登录状态")
        return Session(
            token = tokenData.getString("1"),
            serverSeed = tokenData.getString("2"),
            dhid = data.getJSONObject("1").getString("9")
        ).also { Log.d(TAG, "anonymous login parsed successfully loginType=0") }
    }

    private suspend fun queryStatusOnce(
        active: Session,
        results: List<WifiNetwork>,
        wgs84: GeoPoint
    ): List<SharedStatus> {
        val bd09 = CoordinateConverter.wgs84ToBd09(wgs84)
        val routers = JSONArray().apply { results.take(100).forEach { put(statusRouter(it)) } }
        val request = JSONObject().apply {
            put("1", routers)
            put("2", location(bd09, native = false))
            put("3", baseInfo(active.dhid, 0L))
        }
        val items = post(STATUS_PATH, request, active.serverSeed, active.token)
            .getJSONObject("5").getJSONArray("1")
        Log.d(TAG, "status response parsed input=${results.size} items=${items.length()}")
        return buildList {
            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                add(SharedStatus(item.optString("2").lowercase(), truthy(item.opt("7"))))
            }
        }
    }

    private suspend fun fetchPasswordsOnce(
        active: Session,
        target: WifiNetwork,
        nearby: List<WifiNetwork>,
        wgs84: GeoPoint
    ): List<PasswordCandidate> {
        val bd09 = CoordinateConverter.wgs84ToBd09(wgs84)
        val near = JSONArray().apply { nearby.take(100).forEach { put(nearRouter(it)) } }
        val request = JSONObject().apply {
            put("1", target.ssid)
            put("2", target.bssid.lowercase())
            put("3", target.capabilities)
            put("4", JSONObject.NULL)
            put("6", location(bd09, native = true))
            put("7", near)
            put("8", JSONArray())
            put("9", makeSv())
            put("30", baseInfo(active.dhid, System.currentTimeMillis()))
        }
        val data = post(PASSWORD_PATH, request, active.serverSeed, active.token).getJSONObject("5")
        val passwords = JSONArray(
            decrypt(Base64.decode(data.getString("1"), Base64.DEFAULT), active.serverSeed)
                .toString(Charsets.UTF_8)
        )
        val references = JSONArray(
            decrypt(Base64.decode(data.getString("2"), Base64.DEFAULT), active.serverSeed)
                .toString(Charsets.UTF_8)
        )
        Log.d(TAG, "spotInfo encrypted arrays parsed passwords=${passwords.length()} references=${references.length()}")
        if (!data.has("3") || passwords.length() != references.length()) error("密码响应字段不完整")
        val candidates = buildList {
            for (index in 0 until passwords.length()) {
                val password = passwords.opt(index) as? String ?: continue
                if (password.isEmpty()) continue
                val reference = references.opt(index).let { value ->
                    when (value) {
                        null, JSONObject.NULL -> null
                        is JSONObject, is JSONArray -> value.toString()
                        else -> value.toString()
                    }
                }
                add(PasswordCandidate(password, reference))
            }
        }
        if (candidates.isEmpty()) error("服务器未返回可用密码")
        return candidates
    }

    private suspend fun post(path: String, model: JSONObject, seed: String, token: String?): JSONObject =
        withContext(Dispatchers.IO) {
            val plain = path.toByteArray(Charsets.US_ASCII) + byteArrayOf('\n'.code.toByte()) +
                canonicalJson(model).toByteArray(Charsets.UTF_8)
            val body = encrypt(plain, seed)
            Log.d(TAG, "request start path=$path plainBytes=${plain.size} encryptedBytes=${body.size} authenticated=${token != null}")
            val connection = (URL("https://$HOST$TRANSPORT_PATH").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 30_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                doOutput = true
                setFixedLengthStreamingMode(body.size)
                setRequestProperty("Content-Type", "octet-stream")
                setRequestProperty("User-Agent", "ureq/2.12.1")
                setRequestProperty("Accept-Encoding", "gzip")
                token?.let { setRequestProperty("x-http-token", it) }
            }
            try {
                connection.outputStream.use { it.write(body) }
                val httpCode = connection.responseCode
                val cipherHeader = connection.getHeaderField("x-cypher-type")
                Log.d(TAG, "response headers path=$path http=$httpCode cypher=$cipherHeader encoding=${connection.contentEncoding ?: "none"}")
                if (httpCode != 200) error("HTTP $httpCode")
                val wire = connection.inputStream.use { input ->
                    val stream = if (connection.contentEncoding.equals("gzip", true)) GZIPInputStream(input) else input
                        stream.readBytes().also { if (it.size > 2 * 1024 * 1024) error("响应过大") }
                }
                Log.d(TAG, "response body path=$path bytes=${wire.size}")
                val responseSeed = when (cipherHeader) {
                    "1" -> EXCHANGE_SEED
                    "2" -> seed
                    else -> null
                }
                val decoded = if (responseSeed == null) wire else runCatching {
                    decrypt(wire, responseSeed)
                }.getOrDefault(wire)
                val response = JSONObject(decoded.toString(Charsets.UTF_8))
                val code = response.getInt("1")
                Log.d(TAG, "business response path=$path code=$code decryptedBytes=${decoded.size}")
                if (code != 0) throw ApiException(code, response.optString("2"))
                if (!response.has("5")) error("成功响应缺少数据")
                response
            } catch (error: Throwable) {
                Log.e(TAG, "request failed path=$path type=${error.javaClass.simpleName} message=${error.message}", error)
                throw error
            } finally {
                connection.disconnect()
            }
        }

    private fun deviceInfo(): JSONObject {
        val metrics = context.resources.displayMetrics
        return JSONObject().apply {
            put("1", identities.getOrCreate()); put("2", JSONObject.NULL); put("3", "")
            put("4", Build.BRAND.orEmpty()); put("5", Build.MANUFACTURER.orEmpty())
            put("6", Build.MODEL.orEmpty()); put("7", "android"); put("8", Build.VERSION.SDK_INT.toString())
            put("9", "tencent"); put("10", JSONObject.NULL); put("11", ""); put("12", "wklite")
            put("13", "TT0088"); put("14", 2); put("50", JSONObject.NULL)
            put("51", metrics.heightPixels.toString()); put("52", metrics.widthPixels.toString())
            put("53", Build.FINGERPRINT.orEmpty()); put("54", Build.VERSION.SDK_INT.toString())
            put("55", Build.DISPLAY.orEmpty()); put("56", "false"); put("57", "")
            put("61", JSONObject.NULL); put("62", JSONObject.NULL); put("63", JSONObject.NULL)
        }
    }

    private fun baseInfo(dhid: String, timestamp: Long) = JSONObject().apply {
        listOf("1", "2", "3", "4", "5", "6", "8").forEach { put(it, "") }
        put("7", timestamp); put("9", ""); put("10", dhid); put("11", "TT0088")
        put("12", 250926); put("13", "tencent")
    }

    private fun statusRouter(result: WifiNetwork) = JSONObject().apply {
        put("1", result.ssid); put("2", result.bssid.lowercase())
        put("3", result.capabilities); put("4", result.level)
    }

    private fun nearRouter(result: WifiNetwork) = statusRouter(result).apply {
        put("6", result.level.toDouble()); put("7", security(result.capabilities))
    }

    private fun location(point: GeoPoint, native: Boolean) = JSONObject().apply {
        put("1", point.longitude); put("2", point.latitude); put("3", point.altitude)
        if (native) put("9", JSONObject.NULL)
    }

    private fun makeSv(): String {
        val unsigned = random.nextInt().toLong() and 0xffffffffL
        return b64(encrypt("$unsigned:$SV_VERSION:${System.currentTimeMillis()}".toByteArray(), SV_SEED))
    }

    private fun newSeed() = UUID.randomUUID().toString().replace("-", "").lowercase()
    private fun b64(value: ByteArray) = Base64.encodeToString(value, Base64.NO_WRAP)

    private fun encrypt(value: ByteArray, seed: String): ByteArray = cipher(value, seed, Cipher.ENCRYPT_MODE)
    private fun decrypt(value: ByteArray, seed: String): ByteArray = cipher(value, seed, Cipher.DECRYPT_MODE)

    private fun cipher(value: ByteArray, seed: String, mode: Int): ByteArray {
        val key = seed.toByteArray(Charsets.UTF_8).takeIf { it.size == 32 }
            ?: ByteArray(32) { '0'.code.toByte() }
        return Cipher.getInstance("AES/CBC/PKCS5Padding").run {
            init(mode, SecretKeySpec(key, "AES"), IvParameterSpec(key.copyOfRange(0, 16)))
            doFinal(value)
        }
    }

    private fun canonicalJson(value: Any?): String = when (value) {
        null, JSONObject.NULL -> "null"
        is JSONObject -> value.keys().asSequence().toList().sorted().joinToString(",", "{", "}") {
            JSONObject.quote(it) + ":" + canonicalJson(value.get(it))
        }
        is JSONArray -> (0 until value.length()).joinToString(",", "[", "]") { canonicalJson(value.get(it)) }
        is String -> JSONObject.quote(value)
        is Number -> JSONObject.numberToString(value)
        is Boolean -> value.toString()
        else -> error("不支持的JSON类型 ${value::class.java.name}")
    }

    private fun truthy(value: Any?): Boolean = when (value) {
        is Boolean -> value
        is Number -> value.toInt() != 0
        is String -> value == "1" || value.equals("true", true)
        else -> false
    }

    private fun security(capabilities: String): String = when {
        capabilities.contains("WEP", true) -> "WEP"
        capabilities.contains("WPA", true) || capabilities.contains("PSK", true) ||
            capabilities.contains("SAE", true) -> "WPA"
        else -> "NONE"
    }

    private companion object {
        const val HOST = "api.ttwifi.net"
        const val TRANSPORT_PATH = "/mapi2"
        const val TOKEN_PATH = "/user/token"
        const val STATUS_PATH = "/wifi/status"
        const val PASSWORD_PATH = "/wifi/spotInfo"
        const val EXCHANGE_SEED = "Jk2u#nfP8mJ@9dq%Wcbqvgt89qRNe5v!"
        const val SV_SEED = "9a929a7c118749588b51bb179e358638"
        const val SV_VERSION = "sb250916"
        const val TAG = "WifiLiteProtocol"
    }
}

object CoordinateConverter {
    private const val PI = Math.PI
    private const val A = 6378245.0
    private const val EE = 0.006693421622965943
    private const val X_PI = PI * 3000.0 / 180.0

    fun wgs84ToBd09(point: GeoPoint): GeoPoint {
        val gcj = if (outsideChina(point.longitude, point.latitude)) point else {
            val dLat = transformLat(point.longitude - 105.0, point.latitude - 35.0)
            val dLon = transformLon(point.longitude - 105.0, point.latitude - 35.0)
            val radLat = point.latitude / 180.0 * PI
            val magic = 1 - EE * kotlin.math.sin(radLat).let { it * it }
            val sqrtMagic = kotlin.math.sqrt(magic)
            GeoPoint(
                point.longitude + dLon * 180.0 / (A / sqrtMagic * kotlin.math.cos(radLat) * PI),
                point.latitude + dLat * 180.0 / (A * (1 - EE) / (magic * sqrtMagic) * PI),
                point.altitude
            )
        }
        val z = kotlin.math.sqrt(gcj.longitude * gcj.longitude + gcj.latitude * gcj.latitude) +
            0.00002 * kotlin.math.sin(gcj.latitude * X_PI)
        val theta = kotlin.math.atan2(gcj.latitude, gcj.longitude) +
            0.000003 * kotlin.math.cos(gcj.longitude * X_PI)
        return GeoPoint(z * kotlin.math.cos(theta) + 0.0065, z * kotlin.math.sin(theta) + 0.006, point.altitude)
    }

    private fun outsideChina(lon: Double, lat: Double) = lon !in 72.004..137.8347 || lat !in 0.8293..55.8271

    private fun transformLat(x: Double, y: Double): Double {
        var value = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y +
            0.2 * kotlin.math.sqrt(kotlin.math.abs(x))
        value += (20.0 * kotlin.math.sin(6.0 * x * PI) + 20.0 * kotlin.math.sin(2.0 * x * PI)) * 2.0 / 3.0
        value += (20.0 * kotlin.math.sin(y * PI) + 40.0 * kotlin.math.sin(y / 3.0 * PI)) * 2.0 / 3.0
        return value + (160.0 * kotlin.math.sin(y / 12.0 * PI) + 320 * kotlin.math.sin(y * PI / 30.0)) * 2.0 / 3.0
    }

    private fun transformLon(x: Double, y: Double): Double {
        var value = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y +
            0.1 * kotlin.math.sqrt(kotlin.math.abs(x))
        value += (20.0 * kotlin.math.sin(6.0 * x * PI) + 20.0 * kotlin.math.sin(2.0 * x * PI)) * 2.0 / 3.0
        value += (20.0 * kotlin.math.sin(x * PI) + 40.0 * kotlin.math.sin(x / 3.0 * PI)) * 2.0 / 3.0
        return value + (150.0 * kotlin.math.sin(x / 12.0 * PI) + 300.0 * kotlin.math.sin(x / 30.0 * PI)) * 2.0 / 3.0
    }
}

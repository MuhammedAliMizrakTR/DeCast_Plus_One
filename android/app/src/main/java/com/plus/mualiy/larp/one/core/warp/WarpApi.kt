package com.plus.mualiy.larp.one.core.warp

import com.plus.mualiy.larp.one.core.crypto.Crypto
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Cloudflare WARP registration API client (reverse engineered — see
 * docs/RE-ANALYSIS.md). Zero-dependency: HttpURLConnection + org.json.
 */
object WarpApi {
    private const val API_URL = "https://api.cloudflareclient.com"
    private const val API_VERSION = "v0a5641"
    private const val USER_AGENT = "1.1.1.1/6.38.9-5641 (Android 16.0.0)"
    private const val CLIENT_VERSION = "a-6.38.9-5641"
    const val WARP_SERVER_PUBLIC_KEY = "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo="

    class ApiException(val status: Int, message: String) : Exception("WARP API $status: $message")

    data class Registration(
        val deviceId: String,
        val token: String,
        val privateKey: ByteArray,
        val publicKey: ByteArray,
        val clientId: String,
        val addressV4: String,
        val addressV6: String,
        val accountType: String,
        val warpPlus: Boolean,
        val license: String,
    )

    fun rfc3339Now(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    fun randomInstallId(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /** Register a fresh device (WARP WireGuard tunnel). */
    fun register(): Registration {
        val keys = Crypto.generateKeyPair()
        val body = JSONObject()
            .put("install_id", randomInstallId())
            .put("fcm_token", "")
            .put("tos", rfc3339Now())
            .put("key", b64(keys.publicKey))
            .put("type", "Android")
            .put("model", "PC")
            .put("locale", "en_US")
            .put("warp_enabled", true)
            .put("serial_number", "")
            .put("os_version", "16.0.0")
            .put("key_type", "curve25519")
            .put("tunnel_type", "wireguard")

        val json = request("POST", "/reg", body, token = null)
        val config = json.getJSONObject("config")
        val addresses = config.getJSONObject("interface").getJSONObject("addresses")
        val peer = config.getJSONArray("peers").getJSONObject(0)
        val account = json.getJSONObject("account")
        return Registration(
            deviceId = json.getString("id"),
            token = json.getString("token"),
            privateKey = keys.privateKey,
            publicKey = keys.publicKey,
            clientId = config.optString("client_id", ""),
            addressV4 = addresses.optString("v4", "172.16.0.2"),
            addressV6 = addresses.optString("v6", ""),
            accountType = account.optString("account_type", "free"),
            warpPlus = account.optBoolean("warp_plus", false),
            license = account.optString("license", ""),
        )
    }

    /** Attach a WARP+ license key. */
    fun setLicense(deviceId: String, token: String, license: String): Boolean {
        val json = request(
            "POST", "/reg/$deviceId/account/license",
            JSONObject().put("license", license), token,
        )
        return json.optBoolean("warp_plus", false)
    }

    fun getAccount(deviceId: String, token: String): JSONObject =
        request("GET", "/reg/$deviceId/account", null, token)

    // -- plumbing -----------------------------------------------------------

    private fun request(method: String, path: String, body: JSONObject?, token: String?): JSONObject {
        val url = URL("$API_URL/$API_VERSION$path")
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 20_000
            conn.readTimeout = 20_000
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("CF-Client-Version", CLIENT_VERSION)
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            if (token != null) conn.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                conn.doOutput = true
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = conn.responseCode
            val text = (if (status in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use(BufferedReader::readText) ?: ""
            if (status !in 200..299) throw ApiException(status, text.take(300))
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    private fun b64(bytes: ByteArray): String =
        android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
}

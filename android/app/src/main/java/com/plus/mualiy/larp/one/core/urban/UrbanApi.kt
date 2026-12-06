package com.plus.mualiy.larp.one.core.urban

import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * UrbanVPN backend client — reverse-engineered from the vendor's browser
 * extension (reference: github.com/mingoming43/uvpn). Flow:
 *
 *  1. anonymous registration  → auth token ("anonm")
 *  2. security token exchange → "accs" token
 *  3. countries/server list   → per-server `signature`
 *  4. proxy token exchange    → "accs-proxy" token (HTTP proxy username)
 *
 * The proxy password is the literal string "1". No telemetry endpoints are
 * contacted. Note: UrbanVPN's privacy policy applies to this traffic.
 */
object UrbanApi {
    private const val AUTH_BASE = "https://api-pro.urban-vpn.com/rest/v1"
    private const val STATS_BASE = "https://stats.urban-vpn.com/api/rest/v2"
    private const val CLIENT_APP = "URBAN_VPN_BROWSER_EXTENSION"

    /** HTTP proxy basic-auth password (fixed by the vendor's own client). */
    const val PROXY_PASSWORD = "1"

    data class Token(val value: String, val expiresAtMs: Long)

    data class Server(
        val countryIso2: String,
        val countryTitle: String,
        val host: String,
        val port: Int,
        val ip: String,
        val signature: String,
    )

    class UrbanApiException(message: String) : Exception(message)

    // -- tokens -------------------------------------------------------------

    fun registerAnonymous(): Token {
        val json = request(
            "POST", "$AUTH_BASE/registrations/clientApps/$CLIENT_APP/users/anonymous",
            JSONObject().put(
                "clientApp",
                JSONObject().put("name", CLIENT_APP).put("browser", "CHROME"),
            ),
            token = null,
        )
        return token(json, "anonymous registration")
    }

    fun getSecurityToken(authToken: String): Token {
        val json = request(
            "POST", "$AUTH_BASE/security/tokens/accs",
            JSONObject().put("type", "accs")
                .put("clientApp", JSONObject().put("name", CLIENT_APP)),
            token = authToken,
        )
        return token(json, "security token")
    }

    fun getProxyToken(securityToken: String, serverSignature: String): Token {
        val json = request(
            "POST", "$AUTH_BASE/security/tokens/accs-proxy",
            JSONObject().put("type", "accs-proxy")
                .put("clientApp", JSONObject().put("name", CLIENT_APP))
                .put("signature", serverSignature),
            token = securityToken,
        )
        return token(json, "proxy token")
    }

    // -- server list --------------------------------------------------------

    fun listServers(securityToken: String): List<Server> =
        parseServers(request("GET", "$STATS_BASE/entrypoints/countries", null, securityToken))

    /** Pure JSON → servers projection (unit-testable without the network). */
    fun parseServers(root: JSONObject): List<Server> {
        val out = ArrayList<Server>()
        val countries = root.optJSONObject("countries")?.optJSONArray("elements") ?: return out
        for (i in 0 until countries.length()) {
            val c = countries.getJSONObject(i)
            val iso2 = c.optJSONObject("code")?.optString("iso2", "") ?: ""
            if (iso2.length != 2) continue
            val title = c.optString("title").ifBlank { c.optString("name") }
            val servers = c.optJSONObject("servers")?.optJSONArray("elements") ?: continue
            for (j in 0 until servers.length()) {
                val s = servers.getJSONObject(j)
                val primary = s.optJSONObject("address")?.optJSONObject("primary") ?: continue
                val host = primary.optString("host")
                if (host.isBlank()) continue
                out.add(
                    Server(
                        countryIso2 = iso2.uppercase(),
                        countryTitle = title,
                        host = host,
                        port = primary.optInt("port", 8080),
                        ip = primary.optString("ip"),
                        signature = s.optString("signature", ""),
                    )
                )
            }
        }
        return out
    }

    /** First server of the requested country (prefix match as a fallback). */
    fun pickServer(servers: List<Server>, iso2: String): Server? {
        val code = iso2.uppercase()
        return servers.firstOrNull { it.countryIso2 == code }
            ?: servers.firstOrNull { it.countryIso2.startsWith(code) }
    }

    // -- plumbing -----------------------------------------------------------

    private fun token(json: JSONObject, what: String): Token {
        val value = json.optString("value")
        if (value.isBlank()) throw UrbanApiException("$what: empty token value")
        return Token(value, json.optLong("expirationTime", 0L))
    }

    private fun request(method: String, path: String, body: JSONObject?, token: String?): JSONObject {
        val conn = URL(path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 20_000
            conn.readTimeout = 20_000
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("app", CLIENT_APP)
            conn.setRequestProperty("X-Client-App", CLIENT_APP)
            if (token != null) conn.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                conn.doOutput = true
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = conn.responseCode
            val text = (if (status in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use(BufferedReader::readText) ?: ""
            if (status !in 200..299) throw UrbanApiException("Urban API $status: ${text.take(200)}")
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }
}

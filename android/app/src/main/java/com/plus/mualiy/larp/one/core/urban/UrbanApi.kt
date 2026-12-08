package com.plus.mualiy.larp.one.core.urban

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * UrbanVPN backend client — reverse engineered from the vendor's own clients
 * (browser extension token flow + Android app WireGuard peer exchange).
 *
 * Control-plane flow (all free, no account):
 *
 *  1. anonymous registration      → auth token ("anonm")
 *  2. security token exchange     → "accs" token (HS256, short lived)
 *  3. country/server list         → per-server `signature`
 *  4. proxy token exchange        → "accs-proxy" token (HTTP CONNECT username)
 *  5. WireGuard peer registration → peer public key + endpoint + assigned IP
 *
 * Two data planes are offered by the vendor and both are implemented:
 *
 *  - **Urban LinkX (WireGuard)** — step 5. Real UDP tunnel; used by 2.1 as the
 *    preferred hop because it also carries WARP's UDP packets (see
 *    [UrbanWgTunnel]).
 *  - **HTTP CONNECT proxy** — steps 1–4. Used as the DPI-resistant fallback:
 *    the proxy tunnel can carry Cloudflare MASQUE over TCP 443 (TLS), which is
 *    indistinguishable from ordinary HTTPS.
 *
 * UrbanVPN's privacy policy applies to this traffic; the app states it on the
 * settings screen. No telemetry endpoints are ever contacted.
 */
object UrbanApi {
    private const val AUTH_BASE = "https://api-pro.urban-vpn.com/rest/v1"
    private const val STATS_BASE = "https://stats.urban-vpn.com/api/rest/v2"
    private const val CONFIG_BASE = "https://config-toolbar.urban-vpn.com/rest/v1"

    private const val CLIENT_APP = "URBAN_VPN_BROWSER_EXTENSION"
    private const val WG_CLIENT_APP = "URBAN_VPN_UNBLOCKER_ANDROID_APPLICATION"
    private const val BROWSER = "CHROME"

    /** HTTP proxy basic-auth password (fixed by the vendor's own client). */
    const val PROXY_PASSWORD = "1"

    /** Peer-registration body used by the Android client. */
    private const val WG_REGISTER = "/api/wg/peers/register"
    private const val WG_DISCONNECT = "/api/wg/peers/disconnect"

    data class Token(val value: String, val expiresAtMs: Long) {
        fun isValid(marginMs: Long = 60_000L, nowMs: Long = System.currentTimeMillis()): Boolean =
            value.isNotBlank() && (expiresAtMs <= 0L || expiresAtMs - marginMs > nowMs)
    }

    data class Server(
        val countryIso2: String,
        val countryTitle: String,
        val host: String,
        val port: Int,
        val ip: String,
        val signature: String,
    )

    /** A registered UrbanVPN WireGuard peer, ready for [UrbanWgTunnel]. */
    data class WireGuardConfig(
        val countryIso2: String,
        val privateKey: ByteArray,
        val publicKey: ByteArray,
        val peerPublicKey: String,
        val presharedKey: String,
        val endpointHost: String,
        val endpointPort: Int,
        val address: String,
        val dns: String,
        val mtu: Int,
        val allowedIps: String,
    )

    class UrbanApiException(message: String, val status: Int = 0) : Exception(message)

    /** True when the vendor reports its WireGuard backend as down (503). */
    fun isBackendDown(e: Throwable?): Boolean {
        val m = e?.message ?: return false
        return m.contains("WireGuard Unavailable", true) || m.contains("503")
    }

    // -- session cache -------------------------------------------------------

    private val lock = Any()
    private var skewMs: Long = 0L
    private var cachedAuth: Token? = null
    private var cachedSecurity: Token? = null
    private var cachedServers: List<Server> = emptyList()

    fun resetSession() = synchronized(lock) {
        cachedAuth = null
        cachedSecurity = null
        cachedServers = emptyList()
    }

    /**
     * Anonymous login. Reuses the security token while it is still valid so a
     * reconnect storm (chain → fallback → retry) does not re-register every
     * time, which is what the vendor's own app does too.
     */
    fun securityToken(force: Boolean = false): Token = synchronized(lock) {
        val now = System.currentTimeMillis()
        if (!force && cachedSecurity?.isValid(nowMs = now) == true) return cachedSecurity!!
        val auth = if (!force && cachedAuth?.isValid(nowMs = now) == true) cachedAuth!! else {
            registerAnonymous().also { cachedAuth = it }
        }
        getSecurityToken(auth.value).also { cachedSecurity = it }
    }

    // -- tokens -------------------------------------------------------------

    fun registerAnonymous(): Token {
        val json = request(
            "POST", "$AUTH_BASE/registrations/clientApps/$CLIENT_APP/users/anonymous",
            JSONObject().put(
                "clientApp",
                JSONObject().put("name", CLIENT_APP).put("browser", BROWSER),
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

    /** Cached server list so the picker and the service agree without extra calls. */
    fun servers(): List<Server> = synchronized(lock) {
        if (cachedServers.isNotEmpty()) return cachedServers
        val list = withAuthRetry { token -> listServers(token.value) }
        if (list.isNotEmpty()) cachedServers = list
        return list
    }

    private inline fun <T> withAuthRetry(block: (Token) -> T): T {
        val first = securityToken()
        return try {
            block(first)
        } catch (e: UrbanApiException) {
            if (e.status == 401 || e.status == 403) {
                block(securityToken(force = true))
            } else {
                throw e
            }
        }
    }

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

    /** All candidate servers for the requested country (exact match first, IP-bearing first). */
    fun pickServers(servers: List<Server>, iso2: String): List<Server> {
        val code = iso2.uppercase()
        val exact = servers.filter { it.countryIso2 == code }
        if (exact.isNotEmpty()) {
            return exact.sortedByDescending { it.ip.isNotBlank() }
        }
        return servers.filter { it.countryIso2.startsWith(code) }
            .sortedByDescending { it.ip.isNotBlank() }
    }

    /** First server of the requested country (prefix match as a fallback). */
    fun pickServer(servers: List<Server>, iso2: String): Server? =
        pickServers(servers, iso2).firstOrNull()

    // -- WireGuard peer exchange -------------------------------------------

    /** Which tunnel backend the vendor uses for a country: "wg" when LinkX. */
    fun protocol(countryIso2: String): String {
        val q = "$CONFIG_BASE/configs/vpn?app=$WG_CLIENT_APP&country=${countryIso2.uppercase()}"
        val root = request("GET", q, null, token = null)
        val features: JSONArray = root.optJSONArray("features") ?: return ""
        for (i in 0 until features.length()) {
            val f = features.optJSONObject(i) ?: continue
            if (f.optString("name") == "auto_vpn_protocol") return f.optString("value")
        }
        return ""
    }

    /** Registers a free WireGuard peer and returns the ready-to-dial config. */
    fun registerPeer(countryIso2: String, keys: com.plus.mualiy.larp.one.core.crypto.Crypto.KeyPair): WireGuardConfig {
        val body = JSONObject()
            .put("clientPublicKey", keys.publicKey.toB64())
            .put("wg", JSONObject().put("country", countryIso2.uppercase()))
        val raw = withAuthRetry { token ->
            request("POST", AUTH_BASE + WG_REGISTER, body, token.value, rawBody = true)
        }
        val cfg = parsePeer(raw.optJSONObject("raw") ?: raw, countryIso2)
        return cfg.copy(privateKey = keys.privateKey, publicKey = keys.publicKey)
    }

    /** Best-effort peer release; the peer expires server-side anyway. */
    fun releasePeer(publicKey: ByteArray) {
        runCatching {
            val token = securityToken()
            request(
                "POST", AUTH_BASE + WG_DISCONNECT,
                JSONObject()
                    .put("clientPublicKey", publicKey.toB64())
                    .put("wg", JSONObject()),
                token.value,
            )
        }
    }

    /**
     * Pure parser for the peer-registration reply. The reply is a
     * protobuf-backed JSON blob whose field names are not documented; like the
     * reference client we accept the usual WireGuard spellings and walk nested
     * objects, then fail loudly instead of producing a dead tunnel.
     */
    fun parsePeer(root: JSONObject, countryIso2: String): WireGuardConfig {
        val status = root.optInt("status", 0)
        if (status >= 400) {
            throw UrbanApiException("WireGuard: " + (root.optString("message").ifBlank {
                root.optString("error").ifBlank { "status $status" }
            }))
        }
        val peerKey = firstKeyString(root, "publicKey", "peerPublicKey", "serverPublicKey", "remotePublicKey")
            .takeIf { looksLikeWgKey(it) } ?: ""
        val psk = firstKeyString(root, "presharedKey", "preSharedKey", "preshared")
            .takeIf { looksLikeWgKey(it) } ?: ""
        val endpoint = findEndpoint(root)
        val address = findClientAddress(root)
        val allowed = firstKeyString(root, "allowedIPs", "allowedIps", "allowed")
        val dns = firstKeyString(root, "dns", "dnsServers", "nameservers")
        val mtuStr = firstKeyString(root, "mtu")

        if (peerKey.isBlank() || endpoint.first.isBlank()) {
            throw UrbanApiException(
                "UrbanVPN WireGuard: peer reply has no usable endpoint/key " +
                    "(key=${peerKey.take(6)}…, endpoint=${endpoint.first}); reply=" +
                    root.toString().take(200)
            )
        }
        if (address.isBlank()) {
            throw UrbanApiException(
                "UrbanVPN WireGuard: peer reply has no IPv4 client address; reply=" +
                    root.toString().take(200)
            )
        }
        return WireGuardConfig(
            countryIso2 = countryIso2.uppercase(),
            privateKey = ByteArray(0),
            publicKey = ByteArray(0),
            peerPublicKey = peerKey,
            presharedKey = psk,
            endpointHost = endpoint.first,
            endpointPort = endpoint.second,
            address = address,
            dns = dns.ifBlank { "1.1.1.1" },
            mtu = mtuStr.toIntOrNull()?.takeIf { it in 576..1420 } ?: 1420,
            allowedIps = allowed.ifBlank { "0.0.0.0/0" },
        )
    }

    /** 32-byte key in base64 = 44 chars ending with '='. Checked without
     *  android.util.Base64 so the parser stays unit-testable on the JVM. */
    private fun looksLikeWgKey(s: String): Boolean =
        s.length == 44 && s.endsWith("=") &&
            s.all { it.isLetterOrDigit() || it == '+' || it == '/' || it == '=' }

    /** Every string stored directly under one of [keys], in any nesting depth. */
    internal fun firstKeyString(value: Any?, vararg keys: String): String = keyStrings(value, keys.toSet())
        .firstOrNull { it.isNotBlank() } ?: ""

    private fun keyStrings(value: Any?, keys: Set<String>, out: MutableList<String> = ArrayList()): MutableList<String> {
        when (value) {
            is JSONObject -> {
                val it = value.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    val v = value.opt(k)
                    if (k in keys) {
                        when (v) {
                            is String -> if (v.isNotBlank()) out.add(v)
                            is JSONObject -> collectAddressStrings(v, out)
                            is JSONArray -> for (i in 0 until v.length()) {
                                (v.opt(i) as? String)?.takeIf { it.isNotBlank() }?.let(out::add)
                            }
                        }
                    }
                    keyStrings(v, keys, out)
                }
            }
            is JSONArray -> for (i in 0 until value.length()) keyStrings(value.opt(i), keys, out)
        }
        return out
    }

    /** `{"ip":"10.8.0.2"}`, `{"address":"10.8.0.2/32"}` … */
    private fun collectAddressStrings(obj: JSONObject, out: MutableList<String>) {
        for (k in listOf("ip", "address", "value", "ipv4", "ipAddress", "host")) {
            val v = obj.opt(k)
            if (v is String && v.isNotBlank()) out.add(v)
            if (v is JSONObject) collectAddressStrings(v, out)
        }
        val it = obj.keys()
        while (it.hasNext()) {
            val v = obj.opt(it.next())
            if (v is JSONObject) collectAddressStrings(v, out)
        }
    }

    /**
     * Endpoint may be a `host:port` string, a separate host + port pair, or an
     * object `{"host": "...", "port": 51820}`. The reply is protobuf-backed, so
     * all three shapes show up in the wild.
     */
    internal fun findEndpoint(root: JSONObject): Pair<String, Int> {
        val port = firstKeyString(root, "port", "serverPort", "endpointPort")
            .toIntOrNull()?.takeIf { it in 1..65535 }
        val raw = keyStrings(
            root,
            setOf("endpoint", "serverEndpoint", "serverAddress", "host", "hostname", "serverHost"),
        ).map { it.trim() }.filter { it.isNotBlank() }
        for (candidate in raw) {
            if (candidate.contains('/')) continue
            val colon = candidate.lastIndexOf(':')
            if (colon > 0 && candidate.substring(colon + 1).toIntOrNull() != null &&
                candidate.count { it == ':' } == 1
            ) {
                val host = candidate.substring(0, colon).trim('[', ']')
                val p = candidate.substring(colon + 1).toInt()
                if (host.isNotBlank()) return host to p
            }
        }
        val host = raw.firstOrNull { c ->
            c.count { it == ':' } == 0 && (c.contains('.') || c.any { it.isLetter() }) &&
                c.toIntOrNull() == null
        }
        return if (host != null) host to (port ?: 51820) else "" to (port ?: 51820)
    }

    /**
     * Client address: prefer a private IPv4 (UrbanVPN assigns RFC1918 space),
     * whether it arrives as a plain string, a CIDR or `{"ip": ...}`.
     */
    internal fun findClientAddress(root: JSONObject): String {
        val strings = keyStrings(
            root,
            setOf(
                "address", "clientAddress", "internalAddress", "ipv4", "ipv4Address",
                "ipAddress", "assignedAddress", "ip",
            ),
        ) + allStrings(root)
        val ipv4 = strings.mapNotNull { normalizeIpv4(it) }
        return ipv4.firstOrNull { isPrivateIpv4(it) }
            ?: ipv4.firstOrNull()
            ?: ""
    }

    private fun allStrings(value: Any?, out: MutableList<String> = ArrayList()): MutableList<String> {
        when (value) {
            is JSONObject -> {
                val it = value.keys()
                while (it.hasNext()) allStrings(value.opt(it.next()), out)
            }
            is JSONArray -> for (i in 0 until value.length()) allStrings(value.opt(i), out)
            is String -> out.add(value)
        }
        return out
    }

    private fun normalizeIpv4(raw: String): String? {
        val s = raw.substringBefore('/').substringBefore(',').trim()
        val parts = s.split('.')
        if (parts.size != 4) return null
        for (p in parts) {
            if (p.isEmpty() || p.any { !it.isDigit() }) return null
            val n = p.toIntOrNull() ?: return null
            if (n !in 0..255) return null
        }
        return s
    }

    private fun isPrivateIpv4(ip: String): Boolean {
        val p = ip.split('.').mapNotNull { it.toIntOrNull() }
        if (p.size != 4) return false
        return p[0] == 10 ||
            (p[0] == 172 && p[1] in 16..31) ||
            (p[0] == 192 && p[1] == 168) ||
            (p[0] == 100 && p[1] in 64..127)
    }

    /** First non-empty string under any of [keys], searching nested JSON. */
    internal fun firstString(value: Any?, vararg keys: String): String {
        when (value) {
            is JSONObject -> {
                for (k in keys) {
                    val s = value.optString(k)
                    if (s.isNotBlank()) return s
                }
                val it = value.keys()
                while (it.hasNext()) {
                    val s = firstString(value.opt(it.next()), *keys)
                    if (s.isNotBlank()) return s
                }
            }
            is JSONArray -> {
                for (i in 0 until value.length()) {
                    val s = firstString(value.opt(i), *keys)
                    if (s.isNotBlank()) return s
                }
            }
            // Leaf strings are only trusted when their key matched above; a plain
            // string here means the caller's key list did not match, so it must not
            // be mistaken for e.g. a public key or an endpoint.
            else -> return ""
        }
        return ""
    }

    // -- plumbing -----------------------------------------------------------

    private fun token(json: JSONObject, what: String): Token {
        val value = json.optString("value")
        if (value.isBlank()) throw UrbanApiException("$what: empty token value")
        // The vendor signs expiry against server time; shift to the local clock.
        val exp = json.optLong("expirationTime", 0L)
        return Token(value, if (exp > 0) exp - skewMs else 0L)
    }

    private fun request(
        method: String,
        path: String,
        body: JSONObject?,
        token: String?,
        rawBody: Boolean = false,
    ): JSONObject {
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
            observeClock(conn.getHeaderField("Date"))
            val status = conn.responseCode
            val text = (if (status in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use(BufferedReader::readText) ?: ""
            if (status !in 200..299) {
                throw UrbanApiException(
                    if (status == 503) "UrbanVPN 503: WireGuard Unavailable"
                    else "Urban API $status: ${text.take(200)}",
                    status = status,
                )
            }
            if (text.isBlank()) {
                return JSONObject()
            }
            val parsed = JSONObject(text)
            return if (rawBody) JSONObject().put("raw", parsed) else parsed
        } finally {
            conn.disconnect()
        }
    }

    private fun observeClock(date: String?) {
        if (date.isNullOrBlank()) return
        runCatching {
            val fmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("GMT")
            val server = fmt.parse(date)?.time ?: return
            val delta = server - System.currentTimeMillis()
            synchronized(lock) { if (kotlin.math.abs(delta) < 86_400_000L) skewMs = delta }
        }
    }

    private fun ByteArray.toB64(): String =
        android.util.Base64.encodeToString(this, android.util.Base64.NO_WRAP)
}

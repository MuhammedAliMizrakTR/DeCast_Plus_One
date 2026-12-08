package com.plus.mualiy.larp.one.core.store

import android.content.Context
import android.util.Base64
import com.plus.mualiy.larp.one.core.warp.WarpApi
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Local state: WARP identity (account.json), learned endpoint cache and
 * user settings. Files live in the app's private dir; the account file holds
 * a private key and is written with app-private permissions only.
 */
class AccountStore(context: Context) {

    data class Account(
        val deviceId: String,
        val token: String,
        val privateKey: ByteArray,
        val publicKey: ByteArray,
        val clientId: String,
        val addressV4: String,
        val addressV6: String,
        val license: String,
        val accountType: String,
        val warpPlus: Boolean,
    )

    data class CacheEntry(
        val endpoint: String,
        val alive: Boolean = false,
        val rttMs: Double? = null,
        val replyKind: String? = null,
        val colo: String? = null,
        val loc: String? = null,
        val warpOn: Boolean? = null,
        val observedAt: Long = System.currentTimeMillis(),
    )

    private val dir: File = File(context.filesDir, "decastone").apply { mkdirs() }
    private val accountFile = File(dir, "account.json")
    private val cacheFile = File(dir, "endpoint_cache.json")
    private val prefs = context.getSharedPreferences("larp_settings", Context.MODE_PRIVATE)

    private val fileLock = Any()

    // -- account ------------------------------------------------------------

    fun saveAccount(reg: WarpApi.Registration) = synchronized(fileLock) {
        val json = JSONObject()
            .put("device_id", reg.deviceId)
            .put("token", reg.token)
            .put("private_key", b64(reg.privateKey))
            .put("public_key", b64(reg.publicKey))
            .put("client_id", reg.clientId)
            .put("address_v4", reg.addressV4)
            .put("address_v6", reg.addressV6)
            .put("license", reg.license)
            .put("account_type", reg.accountType)
            .put("warp_plus", reg.warpPlus)
        accountFile.writeText(json.toString())
    }

    fun loadAccount(): Account? = synchronized(fileLock) {
        if (!accountFile.exists()) return null
        return try {
            val json = JSONObject(accountFile.readText())
            Account(
                deviceId = json.getString("device_id"),
                token = json.getString("token"),
                privateKey = unb64(json.getString("private_key")),
                publicKey = unb64(json.getString("public_key")),
                clientId = json.optString("client_id", ""),
                addressV4 = json.optString("address_v4", "172.16.0.2"),
                addressV6 = json.optString("address_v6", ""),
                license = json.optString("license", ""),
                accountType = json.optString("account_type", "free"),
                warpPlus = json.optBoolean("warp_plus", false),
            )
        } catch (_: Exception) { null }
    }

    fun updateLicense(license: String, warpPlus: Boolean, accountType: String) {
        synchronized(fileLock) {
            val acc = loadAccount() ?: return
            saveAccount(
                WarpApi.Registration(
                    acc.deviceId, acc.token, acc.privateKey, acc.publicKey, acc.clientId,
                    acc.addressV4, acc.addressV6, accountType, warpPlus, license,
                )
            )
        }
    }

    fun wipe() = synchronized(fileLock) {
        accountFile.delete()
        cacheFile.delete()
    }

    // -- endpoint cache -----------------------------------------------------

    fun loadEndpointCache(): Map<String, CacheEntry> = synchronized(fileLock) {
        if (!cacheFile.exists()) return emptyMap()
        return try {
            val arr = JSONArray(cacheFile.readText())
            val out = LinkedHashMap<String, CacheEntry>()
            for (i in 0 until arr.length()) {
                val e = arr.getJSONObject(i)
                val entry = CacheEntry(
                    endpoint = e.getString("endpoint"),
                    alive = e.optBoolean("alive", false),
                    rttMs = if (e.has("rtt_ms") && !e.isNull("rtt_ms")) e.getDouble("rtt_ms") else null,
                    replyKind = e.optString("reply_kind", "").ifBlank { null },
                    colo = e.optString("colo", "").ifBlank { null },
                    loc = e.optString("loc", "").ifBlank { null },
                    warpOn = if (e.has("warp_on") && !e.isNull("warp_on")) e.getBoolean("warp_on") else null,
                    observedAt = e.optLong("observed_at", 0L),
                )
                out[entry.endpoint] = entry
            }
            out
        } catch (_: Exception) { emptyMap() }
    }

    fun saveEndpointCache(cache: Map<String, CacheEntry>) {
        val arr = JSONArray()
        for ((_, e) in cache) {
            arr.put(
                JSONObject()
                    .put("endpoint", e.endpoint)
                    .put("alive", e.alive)
                    .put("rtt_ms", e.rttMs)
                    .put("reply_kind", e.replyKind)
                    .put("colo", e.colo)
                    .put("loc", e.loc)
                    .put("warp_on", e.warpOn)
                    .put("observed_at", e.observedAt)
            )
        }
        cacheFile.writeText(arr.toString())
    }

    fun mergeScanResults(results: List<EndpointScannerResult>) {
        val cache = loadEndpointCache().toMutableMap()
        for (r in results) {
            val prev = cache[r.endpoint] ?: CacheEntry(r.endpoint)
            cache[r.endpoint] = prev.copy(
                alive = r.alive,
                rttMs = r.rttMs ?: prev.rttMs,
                replyKind = r.replyKind ?: prev.replyKind,
                observedAt = System.currentTimeMillis(),
            )
        }
        saveEndpointCache(cache)
    }

    fun mergeTrace(endpoint: String, colo: String?, loc: String?, warpOn: Boolean?) {
        val cache = loadEndpointCache().toMutableMap()
        val prev = cache[endpoint] ?: CacheEntry(endpoint)
        cache[endpoint] = prev.copy(
            colo = colo ?: prev.colo, loc = loc ?: prev.loc, warpOn = warpOn ?: prev.warpOn,
            observedAt = System.currentTimeMillis(),
        )
        saveEndpointCache(cache)
    }

    /** Small projection so the store doesn't depend on the scanner module. */
    data class EndpointScannerResult(
        val endpoint: String,
        val alive: Boolean,
        val rttMs: Double?,
        val replyKind: String?,
    )

    // -- settings -----------------------------------------------------------

    var dns: String
        get() = prefs.getString("dns", "1.1.1.1") ?: "1.1.1.1"
        set(v) { prefs.edit().putString("dns", v).apply() }

    var mtu: Int
        get() = prefs.getInt("mtu", 1280)
        set(v) { prefs.edit().putInt("mtu", v).apply() }

    var keepalive: Int
        get() = prefs.getInt("keepalive", 25)
        set(v) { prefs.edit().putInt("keepalive", v).apply() }

    var targetCountry: String?
        get() = prefs.getString("target_country", null)
        set(v) { prefs.edit().putString("target_country", v).apply() }

    var includeV6: Boolean
        get() = prefs.getBoolean("include_v6", false)
        set(v) { prefs.edit().putBoolean("include_v6", v).apply() }

    var includeExperimental: Boolean
        get() = prefs.getBoolean("include_experimental", false)
        set(v) { prefs.edit().putBoolean("include_experimental", v).apply() }

    /**
     * Connection recipe:
     *  - `auto`      UrbanVPN WireGuard → WARP, then UrbanVPN HTTPS → WARP MASQUE,
     *                then direct WARP WireGuard, then direct WARP MASQUE (default)
     *  - `urban`     only the two UrbanVPN hops (no direct WARP)
     *  - `wireguard` direct WARP WireGuard only
     *  - `masque`    direct WARP MASQUE (TCP 443) only
     *  - `proxy`     UrbanVPN HTTPS proxy → WARP MASQUE only
     */
    var transportMode: String
        get() = prefs.getString("transport_mode", "auto") ?: "auto"
        set(v) { prefs.edit().putString("transport_mode", v).apply() }

    /** Keep reconnecting after a drop / failed round. */
    var autoReconnect: Boolean
        get() = prefs.getBoolean("auto_reconnect", true)
        set(v) { prefs.edit().putBoolean("auto_reconnect", v).apply() }

    /** Wrap the UrbanVPN CONNECT attempt in TLS (for networks that only pass TLS). */
    var tlsProxy: Boolean
        get() = prefs.getBoolean("tls_proxy", false)
        set(v) { prefs.edit().putBoolean("tls_proxy", v).apply() }

    /** Appearance: system | dark | light. */
    var themeMode: String
        get() = prefs.getString("theme_mode", "system") ?: "system"
        set(v) { prefs.edit().putString("theme_mode", v).apply() }

    /** Look: liquid (LiquidGlass, default) | material | miui. */
    var themeStyle: String
        get() = prefs.getString("theme_style", "liquid") ?: "liquid"
        set(v) { prefs.edit().putString("theme_style", v).apply() }

    // -- country quality-of-life -------------------------------------------

    var favorites: List<String>
        get() = prefs.getString("favorites", "")
            ?.split(',')?.filter { it.length == 2 } ?: emptyList()
        set(v) {
            prefs.edit().putString("favorites", v.distinct().joinToString(",")).apply()
        }

    fun isFavorite(iso2: String) = favorites.any { it.equals(iso2, true) }

    fun toggleFavorite(iso2: String): Boolean {
        val code = iso2.uppercase()
        val current = favorites.toMutableList()
        val added = if (current.any { it.equals(code, true) }) {
            current.removeAll { it.equals(code, true) }
            false
        } else {
            current.add(0, code)
            true
        }
        favorites = current
        return added
    }

    var recents: List<String>
        get() = prefs.getString("recents", "")
            ?.split(',')?.filter { it.length == 2 } ?: emptyList()
        set(v) {
            prefs.edit().putString("recents", v.distinct().take(6).joinToString(",")).apply()
        }

    fun addRecent(iso2: String) {
        val code = iso2.uppercase()
        recents = listOf(code) + recents.filterNot { it.equals(code, true) }
    }

    /** Drops only the WARP identity so the next connect registers a new key. */
    fun clearAccount() = synchronized(fileLock) {
        accountFile.delete()
    }

    private fun b64(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun unb64(s: String) = Base64.decode(s, Base64.DEFAULT)
}

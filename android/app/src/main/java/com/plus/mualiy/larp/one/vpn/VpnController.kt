package com.plus.mualiy.larp.one.vpn

import com.plus.mualiy.larp.one.core.net.ColoDb
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * App-wide connection state shared between [LarpVpnService] and the Compose UI.
 * Pure data + a StateFlow: no Android dependencies, so it is trivially testable
 * and safe to read from any thread.
 */
object VpnController {

    enum class Status { DISCONNECTED, CONNECTING, VERIFYING, CONNECTED, RETRYING, ERROR }

    enum class Transport(val id: String, val label: String, val short: String) {
        URBAN_WG("urban-wg", "Urban LinkX → WARP", "LinkX"),
        URBAN_HTTPS("urban-https", "UrbanVPN HTTPS → WARP", "HTTPS"),
        WIREGUARD("wireguard", "WARP · WireGuard UDP", "WG"),
        MASQUE("masque", "WARP · MASQUE TCP 443", "MASQUE");

        companion object {
            fun fromId(id: String?): Transport? = entries.firstOrNull { it.id == id }
        }
    }

    data class HopState(
        val id: String,        // "urban" | "warp" | "internet"
        val label: String,
        val state: String,     // idle | wait | up | down
    )

    data class LogLine(val at: Long, val level: String, val text: String) {
        val time: String
            get() = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(at))
    }

    data class ConnectionInfo(
        val status: Status = Status.DISCONNECTED,
        val endpoint: String? = null,
        val country: String? = null,      // requested ISO code
        val exitLoc: String? = null,      // verified egress country (loc=)
        val exitIp: String? = null,       // verified egress IP, when known
        val colo: String? = null,         // verified edge colo
        val attempt: Int = 0,
        val maxAttempts: Int = 0,
        val message: String? = null,
        val transport: String? = null,    // Transport.id of the live tunnel
        val phase: String? = null,        // current step, shown while connecting
        val round: Int = 0,               // retry round counter
        val hops: List<HopState> = emptyList(),
        val txBytes: Long = 0,
        val rxBytes: Long = 0,
        val txSpeed: Long = 0,            // bytes/s, sampled by the service
        val rxSpeed: Long = 0,
        val connectedAt: Long = 0L,
        val logs: List<LogLine> = emptyList(),
    ) {
        val isConnected: Boolean get() = status == Status.CONNECTED
        val isBusy: Boolean
            get() = status == Status.CONNECTING || status == Status.VERIFYING ||
                status == Status.RETRYING
        val countryLabel: String get() = ColoDb.countryName(exitLoc ?: country)
        val flag: String get() = ColoDb.flag(exitLoc ?: country)
        val coloLabel: String get() = ColoDb.lookup(colo)?.label ?: (colo ?: "—")
        val transportLabel: String get() = Transport.fromId(transport)?.label ?: "—"
        val transportShort: String get() = Transport.fromId(transport)?.short ?: "—"
    }

    private const val MAX_LOG = 80

    private val _state = MutableStateFlow(ConnectionInfo())
    val state: StateFlow<ConnectionInfo> = _state

    fun update(transform: (ConnectionInfo) -> ConnectionInfo) {
        _state.value = transform(_state.value)
    }

    fun set(info: ConnectionInfo) {
        _state.value = info
    }

    /** Appends a diagnostic line (newest first) without touching the status. */
    fun log(text: String, level: String = "info") {
        update { info ->
            val line = LogLine(System.currentTimeMillis(), level, text)
            info.copy(logs = (listOf(line) + info.logs).take(MAX_LOG))
        }
    }

    fun reset(message: String? = null) {
        val logs = _state.value.logs
        _state.value = ConnectionInfo(
            status = if (message != null) Status.DISCONNECTED else Status.DISCONNECTED,
            message = message,
            logs = logs,
        )
    }

    /** Deep reset for "erase everything". */
    fun hardReset() {
        _state.value = ConnectionInfo()
    }
}

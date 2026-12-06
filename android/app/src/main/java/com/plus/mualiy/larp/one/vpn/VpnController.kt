package com.plus.mualiy.larp.one.vpn

import com.plus.mualiy.larp.one.core.net.ColoDb
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * App-wide connection state shared between [LarpVpnService] and the Compose UI.
 */
object VpnController {

    enum class Status { DISCONNECTED, CONNECTING, VERIFYING, CONNECTED, ERROR }

    data class ConnectionInfo(
        val status: Status = Status.DISCONNECTED,
        val endpoint: String? = null,
        val country: String? = null,      // requested ISO code
        val exitLoc: String? = null,      // verified egress country (loc=)
        val colo: String? = null,         // verified edge colo
        val attempt: Int = 0,
        val maxAttempts: Int = 0,
        val message: String? = null,
        val txBytes: Long = 0,
        val rxBytes: Long = 0,
        val connectedAt: Long = 0L,
    ) {
        val countryLabel: String get() = ColoDb.countryName(exitLoc ?: country)
        val flag: String get() = ColoDb.flag(exitLoc ?: country)
        val coloLabel: String get() = ColoDb.lookup(colo)?.label ?: (colo ?: "—")
    }

    private val _state = MutableStateFlow(ConnectionInfo())
    val state: StateFlow<ConnectionInfo> = _state

    fun update(transform: (ConnectionInfo) -> ConnectionInfo) {
        _state.value = transform(_state.value)
    }

    fun set(info: ConnectionInfo) {
        _state.value = info
    }

    fun reset(message: String? = null) {
        _state.value = ConnectionInfo(status = Status.DISCONNECTED, message = message)
    }
}

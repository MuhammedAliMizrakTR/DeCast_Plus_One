package com.plus.mualiy.larp.one.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.plus.mualiy.larp.one.core.store.AccountStore
import com.plus.mualiy.larp.one.core.warp.WarpApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * UI state + settings mutations. Persistence stays in [AccountStore]; this
 * class mirrors the relevant subset into a single immutable snapshot so Compose
 * only recomposes when something actually changed.
 *
 * 2.2: endpoint scanning is gone. WARP is always reached through the anycast
 * name `engage.cloudflareclient.com`, so there is no scan state to model.
 */
class MainViewModel(app: Application) : AndroidViewModel(app) {

    data class UiState(
        val accountReady: Boolean = false,
        val warpPlus: Boolean = false,
        val accountType: String = "free",
        val deviceId: String = "",
        val message: String? = null,
        val themeMode: String = "system",
        val themeStyle: String = "liquid",
        val favorites: List<String> = emptyList(),
        val recents: List<String> = emptyList(),
        val autoReconnect: Boolean = true,
        val tlsProxy: Boolean = false,
        val transportMode: String = "auto",
        val dns: String = "1.1.1.1",
        val keepalive: Int = 25,
        val lastCountry: String? = null,
    )

    private val store = AccountStore(app)

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val acc = withContext(Dispatchers.IO) { store.loadAccount() }
            _ui.value = _ui.value.copy(
                accountReady = acc != null,
                warpPlus = acc?.warpPlus ?: false,
                accountType = acc?.accountType ?: "free",
                deviceId = acc?.deviceId?.take(8) ?: "",
                themeMode = store.themeMode,
                themeStyle = store.themeStyle,
                favorites = store.favorites,
                recents = store.recents,
                autoReconnect = store.autoReconnect,
                tlsProxy = store.tlsProxy,
                transportMode = store.transportMode,
                dns = store.dns,
                keepalive = store.keepalive,
                lastCountry = store.targetCountry,
            )
        }
    }

    // -- account ------------------------------------------------------------

    fun ensureAccount(onDone: (() -> Unit)? = null) {
        viewModelScope.launch {
            try {
                _ui.value = _ui.value.copy(message = "WARP hesabı oluşturuluyor…")
                withContext(Dispatchers.IO) {
                    if (store.loadAccount() == null) store.saveAccount(WarpApi.register())
                }
                _ui.value = _ui.value.copy(message = "WARP kimliği hazır ✓")
                refresh()
                onDone?.invoke()
            } catch (e: Exception) {
                _ui.value = _ui.value.copy(message = "Kayıt hatası: ${e.message?.take(120)}")
            }
        }
    }

    /** "Yeni anahtar": drops the WARP identity and registers a brand-new keypair. */
    fun rotateWarpIdentity() {
        viewModelScope.launch {
            try {
                _ui.value = _ui.value.copy(message = "Yeni WARP anahtarı üretiliyor…")
                withContext(Dispatchers.IO) {
                    store.clearAccount()
                    store.saveAccount(WarpApi.register())
                }
                _ui.value = _ui.value.copy(message = "Yeni WARP anahtarı etkin ✓")
                refresh()
            } catch (e: Exception) {
                _ui.value = _ui.value.copy(message = "Anahtar üretilemedi: ${e.message?.take(120)}")
            }
        }
    }

    fun applyLicense(license: String, onResult: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val acc = withContext(Dispatchers.IO) { store.loadAccount() }
                if (acc == null) {
                    onResult("Önce bir WARP hesabı oluşturun")
                    return@launch
                }
                val plus = withContext(Dispatchers.IO) {
                    WarpApi.setLicense(acc.deviceId, acc.token, license.trim())
                }
                withContext(Dispatchers.IO) {
                    store.updateLicense(license.trim(), plus, if (plus) "unlimited" else acc.accountType)
                }
                refresh()
                onResult(if (plus) "WARP+ etkinleştirildi ✓" else "Lisans kabul edildi ✓")
            } catch (e: Exception) {
                onResult(e.message ?: "Lisans hatası")
            }
        }
    }

    fun wipe() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                store.wipe()
                store.targetCountry = null
            }
            com.plus.mualiy.larp.one.vpn.VpnController.hardReset()
            _ui.value = _ui.value.copy(message = "Hesap ve önbellek silindi")
            refresh()
        }
    }

    // -- settings -----------------------------------------------------------

    fun setTransportMode(mode: String) {
        store.transportMode = mode
        refresh()
    }

    fun setThemeMode(mode: String) {
        store.themeMode = mode
        refresh()
    }

    fun setThemeStyle(style: String) {
        store.themeStyle = style
        refresh()
    }

    fun setAutoReconnect(enabled: Boolean) {
        store.autoReconnect = enabled
        refresh()
    }

    fun setTlsProxy(enabled: Boolean) {
        store.tlsProxy = enabled
        refresh()
    }

    fun setKeepalive(seconds: Int) {
        store.keepalive = seconds.coerceIn(0, 3600)
        refresh()
    }

    fun setDns(dns: String) {
        store.dns = dns.trim().ifBlank { "1.1.1.1" }
        refresh()
    }

    fun setTargetCountry(country: String?) {
        store.targetCountry = country?.uppercase()
        refresh()
    }

    fun toggleFavorite(iso2: String): Boolean {
        val added = store.toggleFavorite(iso2)
        refresh()
        return added
    }

    fun clearMessage() {
        _ui.value = _ui.value.copy(message = null)
    }
}

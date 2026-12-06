package com.plus.mualiy.larp.one.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.plus.mualiy.larp.one.core.crypto.Crypto
import com.plus.mualiy.larp.one.core.net.EndpointScanner
import com.plus.mualiy.larp.one.core.net.Endpoints
import com.plus.mualiy.larp.one.core.net.Selector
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
 */
class MainViewModel(app: Application) : AndroidViewModel(app) {

    data class UiState(
        val accountReady: Boolean = false,
        val warpPlus: Boolean = false,
        val accountType: String = "free",
        val deviceId: String = "",
        val scanning: Boolean = false,
        val scanResults: List<EndpointScanner.Result> = emptyList(),
        val aliveCount: Int = 0,
        val learnedCountries: List<Pair<String, Int>> = emptyList(),
        val message: String? = null,
        val themeMode: String = "system",
        val favorites: List<String> = emptyList(),
        val recents: List<String> = emptyList(),
        val autoReconnect: Boolean = true,
        val tlsProxy: Boolean = false,
        val transportMode: String = "auto",
        val dns: String = "1.1.1.1",
        val keepalive: Int = 25,
        val includeV6: Boolean = false,
        val includeExperimental: Boolean = false,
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
            val countries = withContext(Dispatchers.IO) { Selector.availableCountries(store) }
            _ui.value = _ui.value.copy(
                accountReady = acc != null,
                warpPlus = acc?.warpPlus ?: false,
                accountType = acc?.accountType ?: "free",
                deviceId = acc?.deviceId?.take(8) ?: "",
                learnedCountries = countries,
                themeMode = store.themeMode,
                favorites = store.favorites,
                recents = store.recents,
                autoReconnect = store.autoReconnect,
                tlsProxy = store.tlsProxy,
                transportMode = store.transportMode,
                dns = store.dns,
                keepalive = store.keepalive,
                includeV6 = store.includeV6,
                includeExperimental = store.includeExperimental,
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
            }
            _ui.value = _ui.value.copy(message = "Hesap ve önbellek silindi")
            refresh()
        }
    }

    // -- scan ---------------------------------------------------------------

    fun scan() {
        viewModelScope.launch {
            _ui.value = _ui.value.copy(scanning = true, message = "WARP uçları taranıyor…")
            try {
                val keys = withContext(Dispatchers.IO) {
                    store.loadAccount()?.let { Crypto.keyPairFromPrivate(it.privateKey) }
                        ?: Crypto.generateKeyPair()
                }
                val candidates = Endpoints.smartCandidates(
                    perPrefix = 8,
                    ports = Endpoints.DEFAULT_PORTS,
                    includeV6 = store.includeV6,
                    includeExperimental = store.includeExperimental,
                )
                val results = withContext(Dispatchers.IO) {
                    EndpointScanner.scan(candidates, keys, timeoutMs = 1_300, concurrency = 48)
                }
                withContext(Dispatchers.IO) {
                    store.mergeScanResults(
                        results.map {
                            AccountStore.EndpointScannerResult(it.candidate.label, it.alive, it.rttMs, it.replyKind)
                        }
                    )
                }
                val alive = results.count { it.alive }
                _ui.value = _ui.value.copy(
                    scanning = false,
                    scanResults = results.sortedBy { it.rttMs ?: 1e9 },
                    aliveCount = alive,
                    message = "$alive / ${results.size} uç yanıt verdi",
                )
            } catch (e: Exception) {
                _ui.value = _ui.value.copy(
                    scanning = false,
                    message = "Tarama hatası: ${e.message?.take(120)}",
                )
            }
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

    fun setAutoReconnect(enabled: Boolean) {
        store.autoReconnect = enabled
        refresh()
    }

    fun setTlsProxy(enabled: Boolean) {
        store.tlsProxy = enabled
        refresh()
    }

    fun setKeepalive(seconds: Int) {
        store.keepalive = seconds
        refresh()
    }

    fun setDns(dns: String) {
        store.dns = dns
        refresh()
    }

    fun setV6(enabled: Boolean) {
        store.includeV6 = enabled
        refresh()
    }

    fun setExperimental(enabled: Boolean) {
        store.includeExperimental = enabled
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

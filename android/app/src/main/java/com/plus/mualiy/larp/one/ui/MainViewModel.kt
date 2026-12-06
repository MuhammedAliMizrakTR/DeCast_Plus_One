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

class MainViewModel(app: Application) : AndroidViewModel(app) {

    data class UiState(
        val accountReady: Boolean = false,
        val warpPlus: Boolean = false,
        val accountType: String = "free",
        val scanning: Boolean = false,
        val scanResults: List<EndpointScanner.Result> = emptyList(),
        val learnedCountries: List<Pair<String, Int>> = emptyList(),
        val message: String? = null,
    )

    private val store = AccountStore(app)
    val settings = store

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
                learnedCountries = countries,
            )
        }
    }

    fun ensureAccount(onDone: (() -> Unit)? = null) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (store.loadAccount() == null) store.saveAccount(WarpApi.register())
                }
                refresh()
                onDone?.invoke()
            } catch (e: Exception) {
                _ui.value = _ui.value.copy(message = e.message)
            }
        }
    }

    fun scan() {
        viewModelScope.launch {
            _ui.value = _ui.value.copy(scanning = true, message = "Scanning WARP anycast endpoints…")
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
                    EndpointScanner.scan(candidates, keys, timeoutMs = 1_500, concurrency = 48)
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
                    message = "$alive / ${results.size} endpoints alive",
                )
            } catch (e: Exception) {
                _ui.value = _ui.value.copy(scanning = false, message = e.message)
            }
        }
    }

    fun applyLicense(license: String, onResult: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val acc = withContext(Dispatchers.IO) { store.loadAccount() }
                if (acc == null) { onResult("Register an account first"); return@launch }
                val plus = withContext(Dispatchers.IO) {
                    WarpApi.setLicense(acc.deviceId, acc.token, license)
                }
                withContext(Dispatchers.IO) {
                    store.updateLicense(license, plus, if (plus) "unlimited" else acc.accountType)
                }
                refresh()
                onResult(if (plus) "WARP+ activated ✓" else "License accepted")
            } catch (e: Exception) {
                onResult(e.message ?: "license error")
            }
        }
    }

    fun wipe() {
        viewModelScope.launch(Dispatchers.IO) {
            store.wipe()
            refresh()
        }
    }

    fun setTransportMode(mode: String) {
        viewModelScope.launch(Dispatchers.IO) {
            store.transportMode = mode
        }
    }
}

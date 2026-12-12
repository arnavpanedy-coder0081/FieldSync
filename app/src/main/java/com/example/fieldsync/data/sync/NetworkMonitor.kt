package com.example.fieldsync.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

interface NetworkStatusProvider {
    val networkState: StateFlow<NetworkState>
    val isOnline: StateFlow<Boolean>
    fun close()
}

data class NetworkState(
    val isOnline: Boolean = false,
    val isMetered: Boolean = false,
    val transportLabel: String = "Offline"
)

class NetworkMonitor(context: Context) : NetworkStatusProvider {
    private val manager = context.getSystemService(ConnectivityManager::class.java)
    private val _networkState = MutableStateFlow(readCurrentNetworkState())
    override val networkState: StateFlow<NetworkState> = _networkState

    private val _isOnline = MutableStateFlow(_networkState.value.isOnline)
    override val isOnline: StateFlow<Boolean> = _isOnline

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            updateState()
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            updateState(capabilities)
        }

        override fun onLost(network: Network) {
            updateState()
        }
    }

    init {
        runCatching { manager?.registerDefaultNetworkCallback(callback) }
    }

    private fun updateState(explicitCapabilities: NetworkCapabilities? = null) {
        val state = readCurrentNetworkState(explicitCapabilities)
        _networkState.value = state
        _isOnline.value = state.isOnline
    }

    private fun readCurrentNetworkState(explicitCapabilities: NetworkCapabilities? = null): NetworkState {
        val cm = manager ?: return NetworkState()
        val capabilities = explicitCapabilities ?: run {
            val network = cm.activeNetwork ?: return NetworkState()
            cm.getNetworkCapabilities(network) ?: return NetworkState()
        }
        val validated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        if (!validated) return NetworkState(isOnline = false, isMetered = false, transportLabel = "Offline")

        val isMetered = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        val transport = when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            else -> "Connected"
        }
        return NetworkState(
            isOnline = true,
            isMetered = isMetered,
            transportLabel = transport
        )
    }

    override fun close() {
        runCatching { manager?.unregisterNetworkCallback(callback) }
    }
}

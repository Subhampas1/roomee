package com.example.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

interface NetworkMonitor {
    val isOnline: StateFlow<Boolean>
    fun checkConnectivityNow(): Boolean
    fun stop() {}
}

class AndroidNetworkMonitor(context: Context) : NetworkMonitor {
    private val appContext = context.applicationContext
    private val connectivityManager: ConnectivityManager? =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _isOnline = MutableStateFlow(computeIsOnline())
    override val isOnline: StateFlow<Boolean> = _isOnline

    private var callbackRegistered = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _isOnline.value = computeIsOnline()
        }

        override fun onLost(network: Network) {
            _isOnline.value = computeIsOnline()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            _isOnline.value = hasInternetCapability(networkCapabilities) || computeIsOnline()
        }

        override fun onUnavailable() {
            _isOnline.value = false
        }
    }

    init {
        registerCallback()
    }

    private fun registerCallback() {
        val cm = connectivityManager ?: return
        try {
            cm.registerDefaultNetworkCallback(networkCallback)
            callbackRegistered = true
        } catch (_: Exception) {
            callbackRegistered = false
        }
    }

    private fun hasAnyTransport(capabilities: NetworkCapabilities): Boolean {
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }

    private fun hasInternetCapability(capabilities: NetworkCapabilities): Boolean {
        return hasAnyTransport(capabilities) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    @Suppress("DEPRECATION")
    private fun computeIsOnline(): Boolean {
        val cm = connectivityManager ?: return false
        return try {
            val activeNetwork = cm.activeNetwork ?: return false
            val capabilities = cm.getNetworkCapabilities(activeNetwork)
            if (capabilities != null && hasAnyTransport(capabilities)) {
                return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }
            cm.activeNetworkInfo?.isConnected == true
        } catch (_: Exception) {
            false
        }
    }

    override fun checkConnectivityNow(): Boolean {
        val online = computeIsOnline()
        _isOnline.value = online
        return online
    }

    override fun stop() {
        if (callbackRegistered) {
            try {
                connectivityManager?.unregisterNetworkCallback(networkCallback)
            } catch (_: Exception) {
            } finally {
                callbackRegistered = false
            }
        }
    }
}

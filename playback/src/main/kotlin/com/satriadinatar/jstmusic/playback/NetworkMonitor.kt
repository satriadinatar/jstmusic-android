package com.satriadinatar.jstmusic.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper

/** Watches the default network. [onAvailable] runs on the main thread when one appears or changes. */
internal class NetworkMonitor(context: Context, private val onAvailable: () -> Unit) {
    private data class Connection(val network: Network, val isValidated: Boolean)

    private val manager = context.getSystemService(ConnectivityManager::class.java)
    private var connection: Connection? = null

    val isOnline: Boolean get() = connection != null

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val isValidated = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            // Also called for every change in signal strength.
            val changed = Connection(network, isValidated)
            if (changed == connection) return
            connection = changed
            onAvailable()
        }

        override fun onLost(network: Network) {
            connection = null
        }
    }

    fun start() = manager.registerDefaultNetworkCallback(callback, Handler(Looper.getMainLooper()))

    fun stop() = manager.unregisterNetworkCallback(callback)
}

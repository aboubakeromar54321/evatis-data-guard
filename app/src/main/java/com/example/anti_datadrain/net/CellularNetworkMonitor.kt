package com.example.anti_datadrain.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log
import com.example.anti_datadrain.data.DataMeteringEngine
import com.example.anti_datadrain.data.FirewallState
import com.example.anti_datadrain.service.DataKillSwitchService

class CellularNetworkMonitor(context: Context) {
    private val appContext = context.applicationContext
    private val connectivityManager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    fun startMonitoring() {
        if (networkCallback != null) return

        networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                super.onAvailable(network)
                Log.d(TAG, "Network available. Evaluating firewall state...")
                evaluateAndEnforce()
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                super.onCapabilitiesChanged(network, networkCapabilities)
                Log.d(TAG, "Network capabilities changed. Evaluating firewall state...")
                evaluateAndEnforce()
            }

            override fun onLost(network: Network) {
                super.onLost(network)
                Log.d(TAG, "Network lost. Evaluating firewall state...")
                evaluateAndEnforce()
            }
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                connectivityManager?.registerDefaultNetworkCallback(networkCallback!!)
            } else {
                val request = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                connectivityManager?.registerNetworkCallback(request, networkCallback!!)
            }
            evaluateAndEnforce()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register network callback", e)
        }
    }

    fun stopMonitoring() {
        networkCallback?.let { callback ->
            try {
                connectivityManager?.unregisterNetworkCallback(callback)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to unregister network callback", e)
            }
            networkCallback = null
        }
    }

    private fun isWifiConnectedAndValidated(): Boolean {
        val cm = connectivityManager ?: return false
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val activeNetwork = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
                return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            } else {
                val activeInfo = cm.activeNetworkInfo
                return activeInfo != null && activeInfo.isConnected && activeInfo.type == ConnectivityManager.TYPE_WIFI
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error checking Wi-Fi status", e)
            return false
        }
    }

    private fun evaluateAndEnforce() {
        val state = DataMeteringEngine.evaluateFirewallState(appContext)
        val wifiActive = isWifiConnectedAndValidated()

        if (wifiActive) {
            Log.i(TAG, "Wi-Fi is connected and validated. Pausing VPN kill-switch so Wi-Fi works normally.")
            if (DataKillSwitchService.isActive) {
                DataKillSwitchService.stopKillSwitch(appContext)
            }
        } else {
            when (state) {
                FirewallState.LOCKED_NO_PACKAGE -> {
                    Log.w(TAG, "FirewallState is LOCKED_NO_PACKAGE and Wi-Fi is inactive. Enforcing packet-drop via DataKillSwitchService.")
                    if (!DataKillSwitchService.isActive) {
                        DataKillSwitchService.startKillSwitch(appContext)
                    }
                }
                FirewallState.ACTIVE_BUNDLE, FirewallState.PIN_OVERRIDE -> {
                    Log.i(TAG, "FirewallState is $state. Releasing packet-drop block.")
                    if (DataKillSwitchService.isActive) {
                        DataKillSwitchService.stopKillSwitch(appContext)
                    }
                }
            }
        }
    }

    companion object {
        private const val TAG = "CellularNetworkMonitor"
    }
}

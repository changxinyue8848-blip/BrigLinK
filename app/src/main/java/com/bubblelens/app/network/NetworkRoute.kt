package com.bubblelens.app.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.bubblelens.app.settings.AppPreferences
import java.net.Proxy
import java.net.ProxySelector
import java.util.concurrent.TimeUnit
import okhttp3.Dns
import okhttp3.OkHttpClient

class NetworkRoute(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = AppPreferences(appContext)
    private val connectivityManager =
        appContext.getSystemService(ConnectivityManager::class.java)

    fun client(): OkHttpClient {
        val physical = if (preferences.directPhysicalNetwork) findPhysicalNetwork() else null
        applyProcessBinding(physical)
        val builder = OkHttpClient.Builder()
        if (preferences.directPhysicalNetwork) {
            builder.proxy(Proxy.NO_PROXY)
        } else {
            builder.proxySelector(ProxySelector.getDefault())
        }
        if (physical != null) {
            builder.dns(
                object : Dns {
                    override fun lookup(hostname: String) =
                        physical.getAllByName(hostname).toList()
                },
            )
        }
        return builder
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(90, TimeUnit.SECONDS)
            .build()
    }

    @Synchronized
    fun applyPolicy() {
        val physical = if (preferences.directPhysicalNetwork) findPhysicalNetwork() else null
        applyProcessBinding(physical)
    }

    private fun applyProcessBinding(network: Network?) {
        runCatching {
            connectivityManager.bindProcessToNetwork(network)
        }
    }

    fun physicalNetworkName(): String {
        val capabilities = findPhysicalNetwork()
            ?.let(connectivityManager::getNetworkCapabilities)
            ?: return "system"
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            else -> "physical"
        }
    }

    private fun findPhysicalNetwork(): Network? {
        val active = connectivityManager.activeNetwork
        val activeCapabilities = active?.let(connectivityManager::getNetworkCapabilities)
        if (active != null && activeCapabilities != null &&
            !activeCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
            activeCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        ) {
            return active
        }

        val physical = connectivityManager.allNetworks.mapNotNull { network ->
            val capabilities = connectivityManager.getNetworkCapabilities(network)
                ?: return@mapNotNull null
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
                !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            ) {
                return@mapNotNull null
            }
            val priority = when {
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> 3
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> 2
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> 1
                else -> 0
            }
            if (priority == 0) null else network to priority
        }
        return physical.maxByOrNull { it.second }?.first
    }
}

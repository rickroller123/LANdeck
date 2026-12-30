package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.Inet4Address
import java.net.NetworkInterface

data class LocalNetStatus(
    val isConnected: Boolean,
    val isOnLan: Boolean,
    val transportLabel: String,
    val localIpv4: String?,
    val broadcastAddress: String,
)

object LocalNetworkInfo {
    fun read(context: Context): LocalNetStatus {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val activeNetwork = cm?.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }

        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val isEthernet = caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        val isCellular = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val isConnected = caps != null

        val transportLabel = when {
            isWifi -> "Wi-Fi LAN"
            isEthernet -> "Ethernet LAN"
            isCellular -> "Cellular"
            isConnected -> "Connected"
            else -> "Offline"
        }

        val ipv4Info = findLocalIpv4AndBroadcast()
        return LocalNetStatus(
            isConnected = isConnected,
            isOnLan = isWifi || isEthernet,
            transportLabel = transportLabel,
            localIpv4 = ipv4Info?.first,
            broadcastAddress = ipv4Info?.second ?: "255.255.255.255",
        )
    }

    private fun findLocalIpv4AndBroadcast(): Pair<String, String>? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback || nif.isVirtual) continue
                for (ifAddr in nif.interfaceAddresses) {
                    val addr = ifAddr.address
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        val ip = addr.hostAddress ?: continue
                        val bcast = ifAddr.broadcast?.hostAddress ?: "255.255.255.255"
                        return ip to bcast
                    }
                }
            }
            null
        }.getOrNull()
    }
}

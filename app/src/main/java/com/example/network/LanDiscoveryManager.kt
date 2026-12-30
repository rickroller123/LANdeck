package com.example.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.Executors

data class DiscoveredDevice(
    val serviceName: String,
    val serviceType: String,
    val hostAddress: String,
    val port: Int,
)

/**
 * Discovers real PC services on the local network using Android NsdManager (mDNS/DNS-SD).
 * Supports LanDeck agents (_landeck._tcp.), SSH (_ssh._tcp.), and VNC/RFB (_rfb._tcp.).
 */
class LanDiscoveryManager(private val context: Context) {
    private val tag = "LanDiscovery"
    private val nsdManager = context.getSystemService(NsdManager::class.java)
    private val wifiManager = context.applicationContext.getSystemService(WifiManager::class.java)
    private var multicastLock: WifiManager.MulticastLock? = null
    private val resolveExecutor = Executors.newSingleThreadExecutor()

    private val _devices = MutableStateFlow<List<DiscoveredDevice>>(emptyList())
    val devices: StateFlow<List<DiscoveredDevice>> = _devices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val activeListeners = mutableListOf<NsdManager.DiscoveryListener>()
    private val serviceTypes = listOf("_landeck._tcp.", "_ssh._tcp.", "_rfb._tcp.")

    fun startScan() {
        val manager = nsdManager ?: run {
            _statusMessage.value = "Network Service Discovery is unavailable on this device."
            return
        }
        stopScan()
        _devices.value = emptyList()
        _isScanning.value = true
        _statusMessage.value = "Scanning local Wi-Fi for LanDeck, SSH, and VNC hosts…"

        runCatching {
            val lock = wifiManager?.createMulticastLock("landeck_mdns_lock")
            lock?.setReferenceCounted(false)
            lock?.acquire()
            multicastLock = lock
        }.onFailure {
            Log.w(tag, "Unable to acquire multicast lock", it)
        }

        serviceTypes.forEach { type ->
            val listener = object : NsdManager.DiscoveryListener {
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    Log.w(tag, "Start discovery failed for $serviceType: $errorCode")
                }

                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                    Log.w(tag, "Stop discovery failed for $serviceType: $errorCode")
                }

                override fun onDiscoveryStarted(serviceType: String) {
                    Log.d(tag, "Started mDNS scan for $serviceType")
                }

                override fun onDiscoveryStopped(serviceType: String) {
                    Log.d(tag, "Stopped mDNS scan for $serviceType")
                }

                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    resolveService(manager, serviceInfo)
                }

                override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                    _devices.update { list ->
                        list.filterNot { it.serviceName == serviceInfo.serviceName }
                    }
                }
            }
            activeListeners += listener
            runCatching {
                manager.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
            }.onFailure { e ->
                Log.w(tag, "discoverServices failed for $type", e)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveService(manager: NsdManager, serviceInfo: NsdServiceInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                manager.registerServiceInfoCallback(
                    serviceInfo,
                    resolveExecutor,
                    object : NsdManager.ServiceInfoCallback {
                        override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {}
                        override fun onServiceUpdated(updated: NsdServiceInfo) {
                            val hostIp = updated.hostAddresses
                                .firstOrNull { it.address.size == 4 }
                                ?.hostAddress
                                ?: updated.hostAddresses.firstOrNull()?.hostAddress
                                ?: return
                            addResolvedDevice(updated.serviceName, updated.serviceType, hostIp, updated.port)
                            runCatching { manager.unregisterServiceInfoCallback(this) }
                        }

                        override fun onServiceLost() {}
                        override fun onServiceInfoCallbackUnregistered() {}
                    }
                )
            }
        } else {
            runCatching {
                manager.resolveService(
                    serviceInfo,
                    object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                            Log.w(tag, "Resolve failed for ${info.serviceName}: $errorCode")
                        }

                        override fun onServiceResolved(resolved: NsdServiceInfo) {
                            val hostIp = resolved.host?.hostAddress ?: return
                            addResolvedDevice(resolved.serviceName, resolved.serviceType, hostIp, resolved.port)
                        }
                    }
                )
            }
        }
    }

    private fun addResolvedDevice(name: String, type: String, ip: String, port: Int) {
        _devices.update { current ->
            if (current.any { it.hostAddress == ip && it.port == port }) {
                current
            } else {
                current + DiscoveredDevice(
                    serviceName = name,
                    serviceType = type.trimEnd('.'),
                    hostAddress = ip,
                    port = port,
                )
            }
        }
    }

    fun stopScan() {
        val manager = nsdManager
        if (manager != null) {
            activeListeners.forEach { listener ->
                runCatching { manager.stopServiceDiscovery(listener) }
            }
        }
        activeListeners.clear()
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        multicastLock = null
        _isScanning.value = false
    }
}

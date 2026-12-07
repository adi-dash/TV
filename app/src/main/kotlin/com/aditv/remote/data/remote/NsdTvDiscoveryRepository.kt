package com.aditv.remote.data.remote

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.annotation.RequiresApi
import com.aditv.remote.data.model.TvDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.net.Inet4Address
import java.util.concurrent.Executors

/**
 * Live mDNS discovery via Android [NsdManager] targeting `_androidtvremote2._tcp.`.
 */
class NsdTvDiscoveryRepository(
    context: Context,
) : TvDiscoveryRepository {

    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val resolveMutex = Mutex()
    private val callbackExecutor = Executors.newSingleThreadExecutor()

    private val _discoveredDevices = MutableStateFlow<List<TvDevice>>(emptyList())
    override val discoveredDevices: StateFlow<List<TvDevice>> = _discoveredDevices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    override val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var scanTimeoutJob: Job? = null
    private val serviceCallbacks = mutableMapOf<String, NsdManager.ServiceInfoCallback>()

    override fun startDiscovery() {
        stopDiscovery()
        _discoveredDevices.value = emptyList()
        _isScanning.value = true

        acquireMulticastLock()

        val listener = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {
                _isScanning.value = false
                releaseMulticastLock()
            }

            override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {
                _isScanning.value = false
                releaseMulticastLock()
            }

            override fun onDiscoveryStarted(serviceType: String?) {
                _isScanning.value = true
            }

            override fun onDiscoveryStopped(serviceType: String?) {
                _isScanning.value = false
                releaseMulticastLock()
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (serviceInfo.serviceType?.contains("_androidtvremote2") == true) {
                    resolveDiscoveredService(serviceInfo)
                }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                val name = serviceInfo.serviceName ?: return
                _discoveredDevices.update { current ->
                    current.filterNot { it.name == name }
                }
            }
        }

        discoveryListener = listener
        runCatching {
            nsdManager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            _isScanning.value = false
            discoveryListener = null
            releaseMulticastLock()
        }

        scanTimeoutJob = scope.launch {
            delay(SCAN_SHIMMER_WINDOW_MS)
            _isScanning.value = false
        }
    }

    override fun stopDiscovery() {
        scanTimeoutJob?.cancel()
        scanTimeoutJob = null
        _isScanning.value = false

        discoveryListener?.let { listener ->
            runCatching { nsdManager.stopServiceDiscovery(listener) }
        }
        discoveryListener = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            unregisterServiceInfoCallbacks()
        }
        releaseMulticastLock()
    }

    private fun resolveDiscoveredService(serviceInfo: NsdServiceInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            registerServiceInfoCallbackApi34(serviceInfo)
        } else {
            scope.launch {
                resolveServiceLegacy(serviceInfo)
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun registerServiceInfoCallbackApi34(serviceInfo: NsdServiceInfo) {
        val key = serviceInfo.serviceName ?: return
        if (serviceCallbacks.containsKey(key)) return

        val callback = object : NsdManager.ServiceInfoCallback {
            override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) = Unit

            override fun onServiceUpdated(updatedInfo: NsdServiceInfo) {
                val hostAddr = updatedInfo.hostAddresses.firstOrNull { it is Inet4Address }
                    ?: updatedInfo.hostAddresses.firstOrNull()
                    ?: return
                val host = hostAddr.hostAddress ?: return
                val port = if (updatedInfo.port > 0) updatedInfo.port else TvDevice.DEFAULT_REMOTE_PORT
                upsertDiscoveredDevice(
                    name = updatedInfo.serviceName ?: host,
                    host = host,
                    port = port,
                )
            }

            override fun onServiceLost() {
                _discoveredDevices.update { current -> current.filterNot { it.name == key } }
            }

            override fun onServiceInfoCallbackUnregistered() = Unit
        }
        serviceCallbacks[key] = callback
        runCatching {
            nsdManager.registerServiceInfoCallback(serviceInfo, callbackExecutor, callback)
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun unregisterServiceInfoCallbacks() {
        serviceCallbacks.values.forEach { callback ->
            runCatching { nsdManager.unregisterServiceInfoCallback(callback) }
        }
        serviceCallbacks.clear()
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveServiceLegacy(serviceInfo: NsdServiceInfo) {
        resolveMutex.withLock {
            runCatching {
                nsdManager.resolveService(
                    serviceInfo,
                    object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo?, errorCode: Int) = Unit

                        override fun onServiceResolved(resolved: NsdServiceInfo) {
                            val host = resolved.host?.hostAddress ?: return
                            val port = if (resolved.port > 0) resolved.port else TvDevice.DEFAULT_REMOTE_PORT
                            upsertDiscoveredDevice(
                                name = resolved.serviceName ?: host,
                                host = host,
                                port = port,
                            )
                        }
                    },
                )
            }
            delay(180)
        }
    }

    private fun upsertDiscoveredDevice(name: String, host: String, port: Int) {
        val id = "$host:$port"
        val device = TvDevice(
            id = id,
            name = name.ifBlank { "Android TV ($host)" },
            host = host,
            port = port,
            pairingPort = TvDevice.DEFAULT_PAIRING_PORT,
            isPaired = false,
            isSimulated = false,
        )
        _discoveredDevices.update { current ->
            val filtered = current.filterNot { it.host == host && it.port == port }
            filtered + device
        }
    }

    private fun acquireMulticastLock() {
        if (multicastLock == null) {
            multicastLock = wifiManager.createMulticastLock(MULTICAST_LOCK_TAG).apply {
                setReferenceCounted(false)
            }
        }
        runCatching {
            if (multicastLock?.isHeld == false) {
                multicastLock?.acquire()
            }
        }
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        }
    }

    private companion object {
        const val SERVICE_TYPE = "_androidtvremote2._tcp."
        const val MULTICAST_LOCK_TAG = "AdiTvNsdMulticastLock"
        const val SCAN_SHIMMER_WINDOW_MS = 10_000L
    }
}

package com.aditv.remote.data.remote

import com.aditv.remote.data.model.TvDevice
import kotlinx.coroutines.flow.StateFlow

/**
 * Discovers Android TV devices advertising `_androidtvremote2._tcp` on the local network.
 */
interface TvDiscoveryRepository {
    val discoveredDevices: StateFlow<List<TvDevice>>
    val isScanning: StateFlow<Boolean>

    fun startDiscovery()
    fun stopDiscovery()
}

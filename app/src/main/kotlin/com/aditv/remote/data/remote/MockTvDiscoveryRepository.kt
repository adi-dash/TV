package com.aditv.remote.data.remote

import com.aditv.remote.data.model.TvDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Simulated LAN discovery repository used in Loopback / Demo mode so UI scan shimmers,
 * device switching, and PIN pairing can be exercised without a physical TV.
 */
class MockTvDiscoveryRepository : TvDiscoveryRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var scanJob: Job? = null

    private val _discoveredDevices = MutableStateFlow<List<TvDevice>>(emptyList())
    override val discoveredDevices: StateFlow<List<TvDevice>> = _discoveredDevices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    override val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    override fun startDiscovery() {
        scanJob?.cancel()
        _discoveredDevices.value = emptyList()
        _isScanning.value = true
        scanJob = scope.launch {
            delay(950)
            _discoveredDevices.value = SAMPLE_DEVICES
            _isScanning.value = false
        }
    }

    override fun stopDiscovery() {
        scanJob?.cancel()
        scanJob = null
        _isScanning.value = false
    }

    companion object {
        val SAMPLE_DEVICES = listOf(
            TvDevice(
                id = "192.168.1.42:6466",
                name = "Living Room Bravia OLED",
                host = "192.168.1.42",
                port = TvDevice.DEFAULT_REMOTE_PORT,
                pairingPort = TvDevice.DEFAULT_PAIRING_PORT,
                isPaired = false,
                isSimulated = true,
            ),
            TvDevice(
                id = "192.168.1.88:6466",
                name = "Bedroom Shield TV Pro",
                host = "192.168.1.88",
                port = TvDevice.DEFAULT_REMOTE_PORT,
                pairingPort = TvDevice.DEFAULT_PAIRING_PORT,
                isPaired = true,
                isSimulated = true,
            ),
        )
    }
}

package com.aditv.remote.ui.remote

import com.aditv.remote.data.model.AppShortcut
import com.aditv.remote.data.model.ConnectionState
import com.aditv.remote.data.model.MacroExecutionState
import com.aditv.remote.data.model.RemoteMacro
import com.aditv.remote.data.model.TransportMode
import com.aditv.remote.data.model.TvDevice

enum class InputMode {
    DPAD,
    TRACKPAD,
}

data class RemoteUiState(
    val connectionState: ConnectionState = ConnectionState.Disconnected(),
    val transportMode: TransportMode = TransportMode.LIVE_LAN,
    val inputMode: InputMode = InputMode.DPAD,
    val discoveredDevices: List<TvDevice> = emptyList(),
    val savedDevices: List<TvDevice> = emptyList(),
    val appShortcuts: List<AppShortcut> = AppShortcut.DEFAULT_SHORTCUTS,
    val macros: List<RemoteMacro> = RemoteMacro.DEFAULT_PRESETS,
    val macroExecution: MacroExecutionState? = null,
    val autoReconnectEnabled: Boolean = true,
    val isScanning: Boolean = false,
    val isDiscoverySheetOpen: Boolean = false,
    val isKeyboardSheetOpen: Boolean = false,
    val isAppLauncherSheetOpen: Boolean = false,
    val isMacroSheetOpen: Boolean = false,
    val isPowerDialogOpen: Boolean = false,
    val manualHostInput: String = "",
    val manualPortInput: String = TvDevice.DEFAULT_REMOTE_PORT.toString(),
    val manualInputError: String? = null,
    val imeFeedbackError: String? = null,
    val shortcutInputError: String? = null,
    val macroFeedbackError: String? = null,
    val lastCommandLabel: String? = null,
) {
    val isConnected: Boolean
        get() = connectionState is ConnectionState.Connected

    val activeDevice: TvDevice?
        get() = when (connectionState) {
            is ConnectionState.Connected -> connectionState.device
            is ConnectionState.Connecting -> connectionState.device
            is ConnectionState.PairingRequired -> connectionState.device
            is ConnectionState.Disconnected -> connectionState.lastDevice
            ConnectionState.Scanning -> null
        }

    val hasWakeTarget: Boolean
        get() = activeDevice != null || savedDevices.isNotEmpty()

    val activeDeviceName: String
        get() = activeDevice?.name ?: "Select Android TV"

    val volumeLevel: Int
        get() = (connectionState as? ConnectionState.Connected)?.volumeLevel ?: 0

    val isMuted: Boolean
        get() = (connectionState as? ConnectionState.Connected)?.isMuted ?: false

    val channelNumber: Int
        get() = (connectionState as? ConnectionState.Connected)?.channelNumber ?: 1

    val isImeActive: Boolean
        get() = (connectionState as? ConnectionState.Connected)?.isImeActive ?: false

    val activeAppLabel: String?
        get() = (connectionState as? ConnectionState.Connected)?.activeAppLabel

    val pairingState: ConnectionState.PairingRequired?
        get() = connectionState as? ConnectionState.PairingRequired

    val connectingState: ConnectionState.Connecting?
        get() = connectionState as? ConnectionState.Connecting

    val isReconnecting: Boolean
        get() = (connectionState as? ConnectionState.Connecting)?.let { it.reconnectAttempt > 0 } == true

    val disconnectedError: String?
        get() = (connectionState as? ConnectionState.Disconnected)?.reason
}

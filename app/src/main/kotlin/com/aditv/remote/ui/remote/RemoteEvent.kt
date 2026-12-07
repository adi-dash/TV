package com.aditv.remote.ui.remote

import com.aditv.remote.data.model.AppShortcut
import com.aditv.remote.data.model.RemoteDirection
import com.aditv.remote.data.model.RemoteKeyCode
import com.aditv.remote.data.model.RemoteMacro
import com.aditv.remote.data.model.TransportMode
import com.aditv.remote.data.model.TvDevice

sealed interface RemoteEvent {
    data class SelectInputMode(val mode: InputMode) : RemoteEvent
    data class SendKey(
        val keyCode: RemoteKeyCode,
        val direction: RemoteDirection = RemoteDirection.SHORT,
    ) : RemoteEvent

    data class SendText(val text: String) : RemoteEvent
    data object ClearImeFeedback : RemoteEvent

    data object OpenDiscoverySheet : RemoteEvent
    data object DismissDiscoverySheet : RemoteEvent
    data object RefreshDiscovery : RemoteEvent
    data class SetTransportMode(val mode: TransportMode) : RemoteEvent
    data class SetAutoReconnect(val enabled: Boolean) : RemoteEvent

    data class ConnectDevice(val device: TvDevice) : RemoteEvent
    data class UpdateManualHost(val host: String) : RemoteEvent
    data class UpdateManualPort(val port: String) : RemoteEvent
    data object ConnectManual : RemoteEvent
    data class ForgetSavedDevice(val deviceId: String) : RemoteEvent

    data class SubmitPairingPin(val pin: String) : RemoteEvent
    data object CancelPairing : RemoteEvent

    data object Reconnect : RemoteEvent
    data object Disconnect : RemoteEvent

    data object RequestPowerOff : RemoteEvent
    data object ConfirmPowerOff : RemoteEvent
    data object DismissPowerDialog : RemoteEvent

    data object OpenKeyboardSheet : RemoteEvent
    data object DismissKeyboardSheet : RemoteEvent

    data object OpenAppLauncherSheet : RemoteEvent
    data object DismissAppLauncherSheet : RemoteEvent
    data class LaunchApp(val shortcut: AppShortcut) : RemoteEvent
    data class AddAppShortcut(val label: String, val target: String) : RemoteEvent
    data class RemoveAppShortcut(val shortcutId: String) : RemoteEvent

    data object OpenMacroSheet : RemoteEvent
    data object DismissMacroSheet : RemoteEvent
    data class RunMacro(val macro: RemoteMacro) : RemoteEvent
    data object CancelMacro : RemoteEvent
    data object ClearMacroFeedback : RemoteEvent
    data class SaveMacro(val macro: RemoteMacro) : RemoteEvent
    data class DeleteMacro(val macroId: String) : RemoteEvent

    data class OnForegroundResume(val fromQuickSettingsTile: Boolean = false) : RemoteEvent
    data object OnBackgroundPause : RemoteEvent
}

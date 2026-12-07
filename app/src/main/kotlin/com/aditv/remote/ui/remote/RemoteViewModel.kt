package com.aditv.remote.ui.remote

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.aditv.remote.data.model.AppShortcut
import com.aditv.remote.data.model.ConnectionState
import com.aditv.remote.data.model.MacroExecutionState
import com.aditv.remote.data.model.MacroStep
import com.aditv.remote.data.model.RemoteDirection
import com.aditv.remote.data.model.RemoteKeyCode
import com.aditv.remote.data.model.RemoteMacro
import com.aditv.remote.data.model.TransportMode
import com.aditv.remote.data.model.TvDevice
import com.aditv.remote.data.remote.AndroidTvRemoteV2Client
import com.aditv.remote.data.remote.LoopbackTvRemoteClient
import com.aditv.remote.data.remote.MockTvDiscoveryRepository
import com.aditv.remote.data.remote.NsdTvDiscoveryRepository
import com.aditv.remote.data.remote.PairedDevicePersistence
import com.aditv.remote.data.remote.RemoteSessionRegistry
import com.aditv.remote.data.remote.SavedDevicesStore
import com.aditv.remote.data.remote.TvDiscoveryRepository
import com.aditv.remote.data.remote.TvRemoteClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RemoteViewModel(
    private val persistence: PairedDevicePersistence,
    private val liveDiscovery: TvDiscoveryRepository,
    private val demoDiscovery: TvDiscoveryRepository,
    private val liveClient: TvRemoteClient,
    private val demoClient: TvRemoteClient,
    initialMode: TransportMode = TransportMode.LIVE_LAN,
    startDiscoveryOnInit: Boolean = true,
    private val macroStepPacingMs: Long = DEFAULT_MACRO_STEP_PACING_MS,
    private val onConnectionStateChanged: (ConnectionState) -> Unit = {},
) : ViewModel() {

    private val _uiState = MutableStateFlow(RemoteUiState(transportMode = initialMode))
    val uiState: StateFlow<RemoteUiState> = _uiState.asStateFlow()

    private var discoveryObserverJob: Job? = null
    private var scanningObserverJob: Job? = null
    private var clientStateObserverJob: Job? = null
    private var macroJob: Job? = null

    private val activeDiscovery: TvDiscoveryRepository
        get() = when (_uiState.value.transportMode) {
            TransportMode.LIVE_LAN -> liveDiscovery
            TransportMode.LOOPBACK_DEMO -> demoDiscovery
        }

    private val activeClient: TvRemoteClient
        get() = when (_uiState.value.transportMode) {
            TransportMode.LIVE_LAN -> liveClient
            TransportMode.LOOPBACK_DEMO -> demoClient
        }

    init {
        viewModelScope.launch {
            persistence.savedDevices.collectLatest { saved ->
                _uiState.update { it.copy(savedDevices = saved) }
            }
        }
        viewModelScope.launch {
            persistence.appShortcuts.collectLatest { shortcuts ->
                _uiState.update { it.copy(appShortcuts = shortcuts) }
            }
        }
        viewModelScope.launch {
            persistence.macros.collectLatest { macros ->
                _uiState.update { it.copy(macros = macros) }
            }
        }
        viewModelScope.launch {
            persistence.autoReconnectEnabled.collectLatest { enabled ->
                _uiState.update { it.copy(autoReconnectEnabled = enabled) }
            }
        }
        bindActiveTransport(startScan = startDiscoveryOnInit)
    }

    fun onEvent(event: RemoteEvent) {
        when (event) {
            is RemoteEvent.SelectInputMode -> {
                _uiState.update { it.copy(inputMode = event.mode) }
            }

            is RemoteEvent.SendKey -> {
                if (!_uiState.value.isConnected) return
                _uiState.update {
                    it.copy(
                        lastCommandLabel = event.keyCode.label,
                        imeFeedbackError = if (event.keyCode == RemoteKeyCode.SEARCH) null else it.imeFeedbackError,
                    )
                }
                viewModelScope.launch {
                    activeClient.sendKey(event.keyCode, event.direction)
                }
            }

            is RemoteEvent.SendText -> {
                if (!_uiState.value.isConnected) return
                val trimmed = event.text.trim()
                if (trimmed.isEmpty()) {
                    _uiState.update { it.copy(imeFeedbackError = "Enter non-empty text before sending.") }
                    return
                }
                viewModelScope.launch {
                    val result = activeClient.sendText(trimmed)
                    if (result.isSuccess) {
                        _uiState.update {
                            it.copy(
                                isKeyboardSheetOpen = false,
                                imeFeedbackError = null,
                                lastCommandLabel = "Text",
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                imeFeedbackError = result.exceptionOrNull()?.message
                                    ?: "Unable to inject text on TV.",
                            )
                        }
                    }
                }
            }

            RemoteEvent.ClearImeFeedback -> {
                _uiState.update { it.copy(imeFeedbackError = null) }
            }

            RemoteEvent.OpenDiscoverySheet -> {
                _uiState.update { it.copy(isDiscoverySheetOpen = true, manualInputError = null) }
                activeDiscovery.startDiscovery()
            }

            RemoteEvent.DismissDiscoverySheet -> {
                _uiState.update { it.copy(isDiscoverySheetOpen = false, manualInputError = null) }
            }

            RemoteEvent.RefreshDiscovery -> {
                activeDiscovery.startDiscovery()
            }

            is RemoteEvent.SetTransportMode -> {
                if (event.mode == _uiState.value.transportMode) return
                cancelRunningMacro()
                viewModelScope.launch {
                    activeClient.disconnect()
                    activeDiscovery.stopDiscovery()
                    _uiState.update {
                        it.copy(
                            transportMode = event.mode,
                            discoveredDevices = emptyList(),
                            lastCommandLabel = null,
                            imeFeedbackError = null,
                            macroFeedbackError = null,
                        )
                    }
                    bindActiveTransport(startScan = true)
                }
            }

            is RemoteEvent.SetAutoReconnect -> {
                _uiState.update { it.copy(autoReconnectEnabled = event.enabled) }
                viewModelScope.launch {
                    persistence.setAutoReconnectEnabled(event.enabled)
                }
            }

            is RemoteEvent.ConnectDevice -> {
                _uiState.update { it.copy(isDiscoverySheetOpen = false, manualInputError = null) }
                viewModelScope.launch {
                    activeClient.connect(event.device)
                }
            }

            is RemoteEvent.UpdateManualHost -> {
                _uiState.update { it.copy(manualHostInput = event.host, manualInputError = null) }
            }

            is RemoteEvent.UpdateManualPort -> {
                val digitsOnly = event.port.filter { it.isDigit() }.take(5)
                _uiState.update { it.copy(manualPortInput = digitsOnly, manualInputError = null) }
            }

            RemoteEvent.ConnectManual -> {
                val host = _uiState.value.manualHostInput.trim()
                val port = _uiState.value.manualPortInput.trim().toIntOrNull()
                when {
                    host.isBlank() -> {
                        _uiState.update { it.copy(manualInputError = "Enter a TV IP address or hostname.") }
                    }
                    port == null || port !in 1..65535 -> {
                        _uiState.update { it.copy(manualInputError = "Port must be between 1 and 65535.") }
                    }
                    else -> {
                        val manualDevice = TvDevice(
                            id = "$host:$port",
                            name = "Android TV ($host)",
                            host = host,
                            port = port,
                            pairingPort = TvDevice.DEFAULT_PAIRING_PORT,
                            isPaired = false,
                            isSimulated = _uiState.value.transportMode == TransportMode.LOOPBACK_DEMO,
                        )
                        _uiState.update {
                            it.copy(
                                isDiscoverySheetOpen = false,
                                manualInputError = null,
                            )
                        }
                        viewModelScope.launch {
                            activeClient.connect(manualDevice)
                        }
                    }
                }
            }

            is RemoteEvent.ForgetSavedDevice -> {
                viewModelScope.launch {
                    persistence.removeDevice(event.deviceId)
                }
            }

            is RemoteEvent.SubmitPairingPin -> {
                viewModelScope.launch {
                    activeClient.submitPairingPin(event.pin)
                }
            }

            RemoteEvent.CancelPairing -> {
                viewModelScope.launch {
                    activeClient.disconnect()
                }
            }

            RemoteEvent.Reconnect -> {
                val target = _uiState.value.activeDevice
                if (target != null) {
                    viewModelScope.launch {
                        activeClient.connect(target)
                    }
                } else {
                    _uiState.update { it.copy(isDiscoverySheetOpen = true) }
                    activeDiscovery.startDiscovery()
                }
            }

            RemoteEvent.Disconnect -> {
                cancelRunningMacro()
                viewModelScope.launch {
                    activeClient.disconnect()
                }
            }

            RemoteEvent.RequestPowerOff -> {
                if (!_uiState.value.isConnected) return
                _uiState.update { it.copy(isPowerDialogOpen = true) }
            }

            RemoteEvent.ConfirmPowerOff -> {
                cancelRunningMacro()
                _uiState.update {
                    it.copy(
                        isPowerDialogOpen = false,
                        lastCommandLabel = RemoteKeyCode.POWER.label,
                    )
                }
                viewModelScope.launch {
                    activeClient.sendKey(RemoteKeyCode.POWER, RemoteDirection.SHORT)
                }
            }

            RemoteEvent.DismissPowerDialog -> {
                _uiState.update { it.copy(isPowerDialogOpen = false) }
            }

            RemoteEvent.OpenKeyboardSheet -> {
                if (!_uiState.value.isConnected) return
                _uiState.update { it.copy(isKeyboardSheetOpen = true, imeFeedbackError = null) }
            }

            RemoteEvent.DismissKeyboardSheet -> {
                _uiState.update { it.copy(isKeyboardSheetOpen = false, imeFeedbackError = null) }
            }

            RemoteEvent.OpenAppLauncherSheet -> {
                _uiState.update { it.copy(isAppLauncherSheetOpen = true, shortcutInputError = null) }
            }

            RemoteEvent.DismissAppLauncherSheet -> {
                _uiState.update { it.copy(isAppLauncherSheetOpen = false, shortcutInputError = null) }
            }

            is RemoteEvent.LaunchApp -> {
                if (!_uiState.value.isConnected) return
                _uiState.update {
                    it.copy(
                        isAppLauncherSheetOpen = false,
                        lastCommandLabel = event.shortcut.label,
                    )
                }
                viewModelScope.launch {
                    activeClient.launchApp(event.shortcut)
                }
            }

            is RemoteEvent.AddAppShortcut -> {
                val label = event.label.trim()
                val target = event.target.trim()
                when {
                    label.isEmpty() -> {
                        _uiState.update { it.copy(shortcutInputError = "Enter an app name (e.g., Disney+).") }
                    }
                    target.isEmpty() -> {
                        _uiState.update {
                            it.copy(shortcutInputError = "Enter a package name or launch URI (e.g., com.disney.disneyplus).")
                        }
                    }
                    else -> {
                        val slug = label.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "app" }
                        val shortcut = AppShortcut(
                            id = "custom_${slug}_${System.currentTimeMillis()}",
                            label = label,
                            target = target,
                            isDefault = false,
                        )
                        _uiState.update { it.copy(shortcutInputError = null) }
                        viewModelScope.launch {
                            persistence.addAppShortcut(shortcut)
                        }
                    }
                }
            }

            is RemoteEvent.RemoveAppShortcut -> {
                viewModelScope.launch {
                    persistence.removeAppShortcut(event.shortcutId)
                }
            }

            RemoteEvent.OpenMacroSheet -> {
                _uiState.update { it.copy(isMacroSheetOpen = true, macroFeedbackError = null) }
            }

            RemoteEvent.DismissMacroSheet -> {
                _uiState.update { it.copy(isMacroSheetOpen = false, macroFeedbackError = null) }
            }

            is RemoteEvent.RunMacro -> {
                runMacroSequence(event.macro)
            }

            RemoteEvent.CancelMacro -> {
                cancelRunningMacro()
            }

            RemoteEvent.ClearMacroFeedback -> {
                _uiState.update { it.copy(macroFeedbackError = null) }
            }

            is RemoteEvent.SaveMacro -> {
                val cleanName = event.macro.name.trim()
                when {
                    cleanName.isEmpty() -> {
                        _uiState.update { it.copy(macroFeedbackError = "Enter a macro name before saving.") }
                    }
                    event.macro.steps.isEmpty() -> {
                        _uiState.update { it.copy(macroFeedbackError = "Add at least one step to the macro.") }
                    }
                    else -> {
                        _uiState.update { it.copy(macroFeedbackError = null) }
                        val normalized = event.macro.copy(name = cleanName)
                        viewModelScope.launch {
                            persistence.saveMacro(normalized)
                        }
                    }
                }
            }

            is RemoteEvent.DeleteMacro -> {
                if (_uiState.value.macroExecution?.macroId == event.macroId) {
                    cancelRunningMacro()
                }
                viewModelScope.launch {
                    persistence.removeMacro(event.macroId)
                }
            }

            is RemoteEvent.OnForegroundResume -> {
                handleForegroundResume(fromQuickSettingsTile = event.fromQuickSettingsTile)
            }

            RemoteEvent.OnBackgroundPause -> {
                activeDiscovery.stopDiscovery()
            }
        }
    }

    private fun handleForegroundResume(fromQuickSettingsTile: Boolean) {
        val currentState = _uiState.value.connectionState
        if (currentState is ConnectionState.Connected) {
            viewModelScope.launch {
                val stillAlive = activeClient.verifyConnection()
                if (!stillAlive && fromQuickSettingsTile) {
                    val target = _uiState.value.activeDevice ?: _uiState.value.savedDevices.firstOrNull()
                    if (target != null) {
                        activeClient.connect(target)
                    }
                }
            }
            return
        }

        if (currentState is ConnectionState.Disconnected) {
            val target = _uiState.value.activeDevice ?: _uiState.value.savedDevices.firstOrNull()
            when {
                fromQuickSettingsTile && target != null -> {
                    viewModelScope.launch { activeClient.connect(target) }
                }
                fromQuickSettingsTile -> {
                    _uiState.update { it.copy(isDiscoverySheetOpen = true) }
                    activeDiscovery.startDiscovery()
                }
                _uiState.value.autoReconnectEnabled &&
                    _uiState.value.disconnectedError != null &&
                    target != null -> {
                    viewModelScope.launch { activeClient.connect(target) }
                }
            }
        }
    }

    private fun runMacroSequence(macro: RemoteMacro) {
        if (_uiState.value.macroExecution?.macroId == macro.id) {
            cancelRunningMacro()
            return
        }
        if (macro.steps.isEmpty()) {
            _uiState.update { it.copy(macroFeedbackError = "'${macro.name}' has no steps.") }
            return
        }

        val stateSnapshot = _uiState.value
        val wakeTarget = stateSnapshot.activeDevice ?: stateSnapshot.savedDevices.firstOrNull()
        if (!stateSnapshot.isConnected && !macro.isWakeCapable) {
            _uiState.update {
                it.copy(macroFeedbackError = "Connect to a TV to run '${macro.name}'.")
            }
            return
        }
        if (!stateSnapshot.isConnected && wakeTarget == null) {
            _uiState.update {
                it.copy(macroFeedbackError = "No saved TV target found for '${macro.name}'.")
            }
            return
        }

        macroJob?.cancel()
        _uiState.update { it.copy(macroFeedbackError = null, isMacroSheetOpen = false) }

        val effectivePacingMs = macroStepPacingMs.coerceAtLeast(MIN_STEP_PACING_MS)

        macroJob = viewModelScope.launch {
            try {
                if (!activeClient.connectionState.value.let { it is ConnectionState.Connected } && wakeTarget != null) {
                    _uiState.update {
                        it.copy(
                            macroExecution = MacroExecutionState(
                                macroId = macro.id,
                                macroName = macro.name,
                                currentStepIndex = 0,
                                totalSteps = macro.steps.size,
                                currentStepLabel = "Connecting to ${wakeTarget.name}…",
                            ),
                        )
                    }
                    activeClient.connect(wakeTarget)
                    if (activeClient.connectionState.value !is ConnectionState.Connected) {
                        _uiState.update {
                            it.copy(
                                macroFeedbackError = "Could not connect to ${wakeTarget.name} to run '${macro.name}'.",
                            )
                        }
                        return@launch
                    }
                }

                for ((index, step) in macro.steps.withIndex()) {
                    _uiState.update {
                        it.copy(
                            macroExecution = MacroExecutionState(
                                macroId = macro.id,
                                macroName = macro.name,
                                currentStepIndex = index + 1,
                                totalSteps = macro.steps.size,
                                currentStepLabel = step.summaryLabel(),
                            ),
                        )
                    }

                    when (step) {
                        is MacroStep.KeyStep -> {
                            val repeats = step.repeatCount.coerceIn(1, 20)
                            repeat(repeats) { repIdx ->
                                activeClient.sendKey(step.keyCode, step.direction)
                                if (repIdx < repeats - 1) {
                                    delay(effectivePacingMs)
                                }
                            }
                        }
                        is MacroStep.AppLinkStep -> {
                            val normalizedUri = AppShortcut.normalizeAppLaunchUri(step.target)
                            val label = step.label.ifBlank { step.target }
                            activeClient.launchApp(
                                AppShortcut(
                                    id = "macro_app_$index",
                                    label = label,
                                    target = normalizedUri,
                                ),
                            )
                        }
                        is MacroStep.DelayStep -> {
                            delay(step.durationMs.coerceIn(50L, 10_000L))
                        }
                    }

                    if (index < macro.steps.lastIndex && step !is MacroStep.DelayStep) {
                        delay(effectivePacingMs)
                    }
                }

                _uiState.update { it.copy(lastCommandLabel = macro.name) }
            } catch (_: CancellationException) {
                // Clean abort on user cancel or disconnect.
            } finally {
                _uiState.update { current ->
                    if (current.macroExecution?.macroId == macro.id) {
                        current.copy(macroExecution = null)
                    } else {
                        current
                    }
                }
            }
        }
    }

    private fun cancelRunningMacro() {
        macroJob?.cancel()
        macroJob = null
        _uiState.update { it.copy(macroExecution = null) }
    }

    private fun bindActiveTransport(startScan: Boolean) {
        discoveryObserverJob?.cancel()
        scanningObserverJob?.cancel()
        clientStateObserverJob?.cancel()

        discoveryObserverJob = viewModelScope.launch {
            activeDiscovery.discoveredDevices.collectLatest { devices ->
                _uiState.update { it.copy(discoveredDevices = devices) }
            }
        }
        scanningObserverJob = viewModelScope.launch {
            activeDiscovery.isScanning.collectLatest { scanning ->
                _uiState.update { it.copy(isScanning = scanning) }
            }
        }
        clientStateObserverJob = viewModelScope.launch {
            activeClient.connectionState.collectLatest { conn ->
                _uiState.update { it.copy(connectionState = conn) }
                onConnectionStateChanged(conn)
            }
        }

        if (startScan) {
            activeDiscovery.startDiscovery()
        }
    }

    override fun onCleared() {
        cancelRunningMacro()
        liveDiscovery.stopDiscovery()
        demoDiscovery.stopDiscovery()
        (liveClient as? AndroidTvRemoteV2Client)?.release()
        super.onCleared()
    }

    companion object {
        const val MIN_STEP_PACING_MS = 80L
        const val DEFAULT_MACRO_STEP_PACING_MS = 100L

        fun provideFactory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            val store = SavedDevicesStore(appContext)
            val onPaired: suspend (TvDevice) -> Unit = { paired ->
                store.savePairedDevice(paired)
            }
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return RemoteViewModel(
                        persistence = store,
                        liveDiscovery = NsdTvDiscoveryRepository(appContext),
                        demoDiscovery = MockTvDiscoveryRepository(),
                        liveClient = AndroidTvRemoteV2Client(appContext, store, onPaired),
                        demoClient = LoopbackTvRemoteClient(onPaired),
                        initialMode = TransportMode.LIVE_LAN,
                        startDiscoveryOnInit = true,
                        onConnectionStateChanged = { state ->
                            RemoteSessionRegistry.updateConnectionState(appContext, state)
                        },
                    ) as T
                }
            }
        }
    }
}

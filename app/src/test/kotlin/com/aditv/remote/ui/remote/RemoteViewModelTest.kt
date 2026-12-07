package com.aditv.remote.ui.remote

import com.aditv.remote.data.model.AppShortcut
import com.aditv.remote.data.model.ConnectionState
import com.aditv.remote.data.model.MacroExecutionState
import com.aditv.remote.data.model.MacroStep
import com.aditv.remote.data.model.RemoteKeyCode
import com.aditv.remote.data.model.RemoteMacro
import com.aditv.remote.data.model.TransportMode
import com.aditv.remote.data.model.TvDevice
import com.aditv.remote.data.remote.LoopbackTvRemoteClient
import com.aditv.remote.data.remote.MockTvDiscoveryRepository
import com.aditv.remote.data.remote.PairedDevicePersistence
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RemoteViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private class FakePersistence : PairedDevicePersistence {
        private val devicesFlow = MutableStateFlow<List<TvDevice>>(emptyList())
        private val lastIdFlow = MutableStateFlow<String?>(null)
        private val shortcutsFlow = MutableStateFlow(AppShortcut.DEFAULT_SHORTCUTS)
        private val macrosFlow = MutableStateFlow(RemoteMacro.DEFAULT_PRESETS)
        private val autoReconnectFlow = MutableStateFlow(true)
        private val pins = mutableMapOf<String, String>()

        override val savedDevices: Flow<List<TvDevice>> = devicesFlow
        override val lastActiveDeviceId: Flow<String?> = lastIdFlow
        override val appShortcuts: Flow<List<AppShortcut>> = shortcutsFlow
        override val macros: Flow<List<RemoteMacro>> = macrosFlow
        override val autoReconnectEnabled: Flow<Boolean> = autoReconnectFlow

        override suspend fun savePairedDevice(device: TvDevice) {
            devicesFlow.value = devicesFlow.value.filterNot { it.id == device.id } + device.copy(isPaired = true)
            lastIdFlow.value = device.id
        }

        override suspend fun removeDevice(deviceId: String) {
            devicesFlow.value = devicesFlow.value.filterNot { it.id == deviceId }
            pins.remove(deviceId)
        }

        override suspend fun getPinnedFingerprint(deviceId: String, host: String): String? {
            return pins[deviceId] ?: pins[host]
        }

        override suspend fun savePinnedFingerprint(deviceId: String, host: String, fingerprint: String) {
            pins[deviceId] = fingerprint
            pins[host] = fingerprint
        }

        override suspend fun clearPinnedFingerprint(deviceId: String, host: String) {
            pins.remove(deviceId)
            pins.remove(host)
        }

        override suspend fun addAppShortcut(shortcut: AppShortcut) {
            shortcutsFlow.value = shortcutsFlow.value + shortcut
        }

        override suspend fun removeAppShortcut(shortcutId: String) {
            shortcutsFlow.value = shortcutsFlow.value.filterNot { it.id == shortcutId }
        }

        override suspend fun saveMacro(macro: RemoteMacro) {
            val current = macrosFlow.value
            val idx = current.indexOfFirst { it.id == macro.id }
            macrosFlow.value = if (idx >= 0) {
                current.toMutableList().apply { set(idx, macro) }
            } else {
                current + macro
            }
        }

        override suspend fun removeMacro(macroId: String) {
            macrosFlow.value = macrosFlow.value.filterNot { it.id == macroId }
        }

        override suspend fun setAutoReconnectEnabled(enabled: Boolean) {
            autoReconnectFlow.value = enabled
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        persistence: FakePersistence = FakePersistence(),
        demoClient: LoopbackTvRemoteClient = LoopbackTvRemoteClient(onDevicePaired = { }),
    ): RemoteViewModel {
        val liveDiscovery = MockTvDiscoveryRepository()
        val demoDiscovery = MockTvDiscoveryRepository()
        val liveClient = LoopbackTvRemoteClient(onDevicePaired = { })
        return RemoteViewModel(
            persistence = persistence,
            liveDiscovery = liveDiscovery,
            demoDiscovery = demoDiscovery,
            liveClient = liveClient,
            demoClient = demoClient,
            initialMode = TransportMode.LIVE_LAN,
            startDiscoveryOnInit = false,
            macroStepPacingMs = 100L,
        )
    }

    @Test
    fun defaultTransportModeIsLiveLan_andLoopbackSupportsPairingImeSearchAndLauncher() = runTest {
        val persistence = FakePersistence()
        val demoClient = LoopbackTvRemoteClient(onDevicePaired = { persistence.savePairedDevice(it) })
        val vm = createViewModel(persistence = persistence, demoClient = demoClient)

        assertEquals(TransportMode.LIVE_LAN, vm.uiState.value.transportMode)
        assertTrue(vm.uiState.value.autoReconnectEnabled)

        vm.onEvent(RemoteEvent.SetTransportMode(TransportMode.LOOPBACK_DEMO))
        advanceUntilIdle()
        assertEquals(TransportMode.LOOPBACK_DEMO, vm.uiState.value.transportMode)

        val unpairedTv = MockTvDiscoveryRepository.SAMPLE_DEVICES.first()
        vm.onEvent(RemoteEvent.ConnectDevice(unpairedTv))
        advanceUntilIdle()
        assertTrue(vm.uiState.value.connectionState is ConnectionState.PairingRequired)

        // Mismatch PIN triggers clear retry error state
        vm.onEvent(RemoteEvent.SubmitPairingPin(LoopbackTvRemoteClient.REJECTED_TEST_PIN))
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.pairingState?.errorMessage)

        // Valid 6-hex PIN completes pairing and saves device
        vm.onEvent(RemoteEvent.SubmitPairingPin("A1B2C3"))
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isConnected)
        assertEquals(1, vm.uiState.value.savedDevices.size)

        // Blank text guard & inactive IME feedback keep KeyboardInputSheet open with error
        vm.onEvent(RemoteEvent.OpenKeyboardSheet)
        vm.onEvent(RemoteEvent.SendText("   "))
        assertNotNull(vm.uiState.value.imeFeedbackError)
        assertTrue(vm.uiState.value.isKeyboardSheetOpen)

        vm.onEvent(RemoteEvent.SendText("Inception"))
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.imeFeedbackError)
        assertTrue(vm.uiState.value.isKeyboardSheetOpen)

        // Triggering KEYCODE_SEARCH activates IME so text injection succeeds
        vm.onEvent(RemoteEvent.SendKey(RemoteKeyCode.SEARCH))
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isImeActive)

        vm.onEvent(RemoteEvent.SendText("Inception"))
        advanceUntilIdle()
        assertNull(vm.uiState.value.imeFeedbackError)
        assertFalse(vm.uiState.value.isKeyboardSheetOpen)

        // Voice Assist & Quick App Launcher shortcuts
        vm.onEvent(RemoteEvent.SendKey(RemoteKeyCode.VOICE_ASSIST))
        advanceUntilIdle()
        assertEquals(RemoteKeyCode.VOICE_ASSIST.label, vm.uiState.value.lastCommandLabel)

        val initialCount = vm.uiState.value.appShortcuts.size
        vm.onEvent(RemoteEvent.AddAppShortcut("Disney+", "com.disney.disneyplus"))
        advanceUntilIdle()
        assertEquals(initialCount + 1, vm.uiState.value.appShortcuts.size)

        val disney = vm.uiState.value.appShortcuts.last()
        vm.onEvent(RemoteEvent.LaunchApp(disney))
        advanceUntilIdle()
        assertEquals("Disney+", vm.uiState.value.activeAppLabel)

        vm.onEvent(RemoteEvent.RemoveAppShortcut(disney.id))
        advanceUntilIdle()
        assertEquals(initialCount, vm.uiState.value.appShortcuts.size)

        // Volume & Trackpad toggle & Disconnect
        val initialVol = vm.uiState.value.volumeLevel
        vm.onEvent(RemoteEvent.SendKey(RemoteKeyCode.VOLUME_UP))
        advanceUntilIdle()
        assertEquals(initialVol + 2, vm.uiState.value.volumeLevel)

        vm.onEvent(RemoteEvent.SelectInputMode(InputMode.TRACKPAD))
        assertEquals(InputMode.TRACKPAD, vm.uiState.value.inputMode)

        vm.onEvent(RemoteEvent.Disconnect)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.connectionState is ConnectionState.Disconnected)
    }

    @Test
    fun macroExecution_sequencesStepsRepeatsAndSupportsMidRunCancellation() = runTest {
        val persistence = FakePersistence()
        val demoClient = LoopbackTvRemoteClient(onDevicePaired = { persistence.savePairedDevice(it) })
        val vm = createViewModel(persistence = persistence, demoClient = demoClient)

        vm.onEvent(RemoteEvent.SetTransportMode(TransportMode.LOOPBACK_DEMO))
        advanceUntilIdle()

        val pairedTv = MockTvDiscoveryRepository.SAMPLE_DEVICES[1]
        vm.onEvent(RemoteEvent.ConnectDevice(pairedTv))
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isConnected)

        val volStart = vm.uiState.value.volumeLevel
        val chainMacro = RemoteMacro(
            id = "test_chain",
            name = "Quiet + YouTube",
            steps = listOf(
                MacroStep.KeyStep(RemoteKeyCode.VOLUME_DOWN, repeatCount = 2),
                MacroStep.DelayStep(300L),
                MacroStep.AppLinkStep("https://www.youtube.com", "YouTube"),
            ),
        )

        vm.onEvent(RemoteEvent.RunMacro(chainMacro))
        runCurrent()
        // Step 1 executes first key immediately, then awaits inter-repeat delay; macroExecution is active
        val step1: MacroExecutionState? = vm.uiState.value.macroExecution
        assertNotNull(step1)
        assertEquals(1, step1?.currentStepIndex)
        assertEquals(3, step1?.totalSteps)

        advanceUntilIdle()
        assertNull(vm.uiState.value.macroExecution)
        assertEquals(volStart - 4, vm.uiState.value.volumeLevel)
        assertEquals("YouTube", vm.uiState.value.activeAppLabel)
        assertEquals("Quiet + YouTube", vm.uiState.value.lastCommandLabel)

        // Mid-run cancellation aborts before trailing app launch executes
        val slowMacro = RemoteMacro(
            id = "test_cancel",
            name = "Slow Macro",
            steps = listOf(
                MacroStep.KeyStep(RemoteKeyCode.HOME),
                MacroStep.DelayStep(2_000L),
                MacroStep.AppLinkStep("https://www.netflix.com", "Netflix"),
            ),
        )
        vm.onEvent(RemoteEvent.RunMacro(slowMacro))
        advanceTimeBy(250L)
        runCurrent()
        assertNotNull(vm.uiState.value.macroExecution)

        vm.onEvent(RemoteEvent.CancelMacro)
        advanceUntilIdle()
        assertNull(vm.uiState.value.macroExecution)
        // Active app must remain YouTube (Netflix step was aborted)
        assertEquals("YouTube", vm.uiState.value.activeAppLabel)
    }

    @Test
    fun disconnectedMacroGating_autoReconnectAndMacroCrudPersistenceWorkCorrectly() = runTest {
        val persistence = FakePersistence()
        val demoClient = LoopbackTvRemoteClient(onDevicePaired = { persistence.savePairedDevice(it) })
        val vm = createViewModel(persistence = persistence, demoClient = demoClient)

        vm.onEvent(RemoteEvent.SetTransportMode(TransportMode.LOOPBACK_DEMO))
        advanceUntilIdle()

        // Non-wake macro while disconnected sets feedback error and stays disconnected
        val nonWake = RemoteMacro.DEFAULT_PRESETS.first()
        vm.onEvent(RemoteEvent.RunMacro(nonWake))
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.macroFeedbackError)
        assertFalse(vm.uiState.value.isConnected)

        // Wake-capable macro with saved paired TV connects and executes its sequence
        val pairedTv = MockTvDiscoveryRepository.SAMPLE_DEVICES[1]
        persistence.savePairedDevice(pairedTv)
        advanceUntilIdle()

        val wakeOnly = RemoteMacro(
            id = "wake_mute",
            name = "Wake & Mute",
            steps = listOf(MacroStep.KeyStep(RemoteKeyCode.VOLUME_MUTE)),
            isWakeCapable = true,
        )
        vm.onEvent(RemoteEvent.RunMacro(wakeOnly))
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isConnected)
        assertTrue(vm.uiState.value.isMuted)
        assertNull(vm.uiState.value.macroFeedbackError)

        // Macro Save / Delete & Auto-Reconnect toggle persist
        val initialMacros = vm.uiState.value.macros.size
        val custom = RemoteMacro(
            id = "custom_1",
            name = "Search Mode",
            steps = listOf(MacroStep.KeyStep(RemoteKeyCode.SEARCH)),
        )
        vm.onEvent(RemoteEvent.SaveMacro(custom))
        advanceUntilIdle()
        assertEquals(initialMacros + 1, vm.uiState.value.macros.size)

        vm.onEvent(RemoteEvent.DeleteMacro(custom.id))
        advanceUntilIdle()
        assertEquals(initialMacros, vm.uiState.value.macros.size)

        vm.onEvent(RemoteEvent.SetAutoReconnect(false))
        advanceUntilIdle()
        assertFalse(vm.uiState.value.autoReconnectEnabled)
    }

    @Test
    fun backgroundPause_stopsMdnsDiscovery_andQuickSettingsResume_connectsSavedTvOrOpensDiscovery() = runTest {
        val persistence = FakePersistence()
        val demoClient = LoopbackTvRemoteClient(onDevicePaired = { persistence.savePairedDevice(it) })
        val observedStates = mutableListOf<ConnectionState>()
        val vm = RemoteViewModel(
            persistence = persistence,
            liveDiscovery = MockTvDiscoveryRepository(),
            demoDiscovery = MockTvDiscoveryRepository(),
            liveClient = LoopbackTvRemoteClient(),
            demoClient = demoClient,
            initialMode = TransportMode.LOOPBACK_DEMO,
            startDiscoveryOnInit = true,
            onConnectionStateChanged = { observedStates += it },
        )

        runCurrent()
        assertTrue(vm.uiState.value.isScanning)
        vm.onEvent(RemoteEvent.OnBackgroundPause)
        runCurrent()
        assertFalse(vm.uiState.value.isScanning)

        // Quick Settings launch with no saved TV opens discovery sheet and starts scan
        vm.onEvent(RemoteEvent.OnForegroundResume(fromQuickSettingsTile = true))
        runCurrent()
        assertTrue(vm.uiState.value.isDiscoverySheetOpen)
        assertTrue(vm.uiState.value.isScanning)
        advanceUntilIdle()

        // Quick Settings launch with a saved paired TV auto-connects and reports Connected state
        val pairedTv = MockTvDiscoveryRepository.SAMPLE_DEVICES[1]
        persistence.savePairedDevice(pairedTv)
        advanceUntilIdle()

        vm.onEvent(RemoteEvent.OnForegroundResume(fromQuickSettingsTile = true))
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isConnected)
        assertTrue(observedStates.any { it is ConnectionState.Connected })
    }

    @Test
    fun foregroundResume_detectsStaleSocketViaVerifyConnection() = runTest {
        val persistence = FakePersistence()
        val demoClient = LoopbackTvRemoteClient(onDevicePaired = { persistence.savePairedDevice(it) })
        val vm = createViewModel(persistence = persistence, demoClient = demoClient)

        vm.onEvent(RemoteEvent.SetTransportMode(TransportMode.LOOPBACK_DEMO))
        advanceUntilIdle()

        val pairedTv = MockTvDiscoveryRepository.SAMPLE_DEVICES[1]
        vm.onEvent(RemoteEvent.ConnectDevice(pairedTv))
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isConnected)

        demoClient.simulateStaleSocketOnVerify = true
        vm.onEvent(RemoteEvent.OnForegroundResume(fromQuickSettingsTile = false))
        advanceUntilIdle()

        assertTrue(vm.uiState.value.connectionState is ConnectionState.Disconnected)
        assertEquals("Stale socket detected on resume", vm.uiState.value.disconnectedError)
    }
}

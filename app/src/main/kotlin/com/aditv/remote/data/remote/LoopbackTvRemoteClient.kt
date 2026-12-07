package com.aditv.remote.data.remote

import com.aditv.remote.data.model.AppShortcut
import com.aditv.remote.data.model.ConnectionState
import com.aditv.remote.data.model.RemoteDirection
import com.aditv.remote.data.model.RemoteKeyCode
import com.aditv.remote.data.model.TvDevice
import com.aditv.remote.data.remote.protocol.PairingSecretCrypto
import com.aditv.remote.data.remote.protocol.RemoteV2FrameCodec
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Working loopback/mock implementation of [TvRemoteClient] wired to the same
 * Android TV Remote v2 framing & keycode contract for offline verification and demo mode.
 *
 * - Unpaired devices prompt for a 6-character hex PIN.
 * - Entering `000000` intentionally triggers a mismatch error to verify retry UX.
 * - Triggering [RemoteKeyCode.SEARCH] marks IME active so text injection can be tested offline.
 */
class LoopbackTvRemoteClient(
    private val onDevicePaired: suspend (TvDevice) -> Unit = {},
    private val initialImeActive: Boolean = false,
) : TvRemoteClient {

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected())
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _emittedFrames = MutableStateFlow<List<ByteArray>>(emptyList())
    val emittedFrames: StateFlow<List<ByteArray>> = _emittedFrames.asStateFlow()

    private var activeDevice: TvDevice? = null

    var simulateStaleSocketOnVerify: Boolean = false

    override suspend fun connect(device: TvDevice) {
        activeDevice = device
        _connectionState.value = ConnectionState.Connecting(device)
        delay(320)
        if (device.isPaired) {
            _connectionState.value = ConnectionState.Connected(
                device = device,
                isImeActive = initialImeActive,
            )
        } else {
            _connectionState.value = ConnectionState.PairingRequired(device = device)
        }
    }

    override suspend fun submitPairingPin(pin: String): Result<Unit> {
        val device = activeDevice
            ?: return Result.failure(IllegalStateException("No device selected for pairing"))
        val normalized = pin.trim().uppercase()
        val parsed = PairingSecretCrypto.parseHexPin(normalized)
        if (parsed == null) {
            val msg = "Enter a 6-character hex PIN (0–9, A–F)."
            _connectionState.value = ConnectionState.PairingRequired(
                device = device,
                errorMessage = msg,
            )
            return Result.failure(IllegalArgumentException(msg))
        }

        _connectionState.value = ConnectionState.PairingRequired(
            device = device,
            isSubmitting = true,
        )
        delay(260)

        if (normalized == REJECTED_TEST_PIN) {
            val msg = "PIN mismatch. Check the 6-hex code displayed on ${device.name}."
            _connectionState.value = ConnectionState.PairingRequired(
                device = device,
                errorMessage = msg,
                isSubmitting = false,
            )
            return Result.failure(IllegalArgumentException(msg))
        }

        val paired = device.copy(isPaired = true)
        activeDevice = paired
        onDevicePaired(paired)
        _connectionState.value = ConnectionState.Connected(
            device = paired,
            isImeActive = initialImeActive,
        )
        return Result.success(Unit)
    }

    override suspend fun sendKey(keyCode: RemoteKeyCode, direction: RemoteDirection) {
        val current = _connectionState.value as? ConnectionState.Connected ?: return
        val frame = RemoteV2FrameCodec.buildRemoteKeyInject(keyCode, direction)
        _emittedFrames.value = (_emittedFrames.value + frame).takeLast(32)

        if (direction == RemoteDirection.END_LONG) return

        when (keyCode) {
            RemoteKeyCode.VOLUME_UP -> {
                _connectionState.value = current.copy(
                    volumeLevel = (current.volumeLevel + 2).coerceAtMost(100),
                    isMuted = false,
                )
            }
            RemoteKeyCode.VOLUME_DOWN -> {
                _connectionState.value = current.copy(
                    volumeLevel = (current.volumeLevel - 2).coerceAtLeast(0),
                )
            }
            RemoteKeyCode.VOLUME_MUTE -> {
                _connectionState.value = current.copy(isMuted = !current.isMuted)
            }
            RemoteKeyCode.CHANNEL_UP -> {
                _connectionState.value = current.copy(
                    channelNumber = (current.channelNumber + 1).coerceAtMost(999),
                )
            }
            RemoteKeyCode.CHANNEL_DOWN -> {
                _connectionState.value = current.copy(
                    channelNumber = (current.channelNumber - 1).coerceAtLeast(1),
                )
            }
            RemoteKeyCode.SEARCH -> {
                _connectionState.value = current.copy(isImeActive = true)
            }
            RemoteKeyCode.POWER -> {
                _connectionState.value = ConnectionState.Disconnected(
                    reason = "${current.device.name} powered off",
                    lastDevice = current.device,
                )
            }
            else -> Unit
        }
    }

    override suspend fun sendText(text: String): Result<Unit> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter text before sending."))
        }
        val current = _connectionState.value as? ConnectionState.Connected
            ?: return Result.failure(IllegalStateException("Connect to a TV before sending text."))
        if (!current.isImeActive) {
            return Result.failure(
                ImeNotActiveException("No text field is active on your TV. Tap Open TV Search or focus a text box first."),
            )
        }
        val frame = RemoteV2FrameCodec.buildRemoteImeBatchEdit(
            text = trimmed,
            imeCounter = current.imeCounter,
            fieldCounter = current.fieldCounter,
        )
        _emittedFrames.value = (_emittedFrames.value + frame).takeLast(32)
        return Result.success(Unit)
    }

    override suspend fun launchApp(shortcut: AppShortcut): Result<Unit> {
        val current = _connectionState.value as? ConnectionState.Connected
            ?: return Result.failure(IllegalStateException("Connect to a TV before launching apps."))
        val uri = AppShortcut.normalizeAppLaunchUri(shortcut.target)
        if (uri.isEmpty()) {
            return Result.failure(IllegalArgumentException("App shortcut target is empty."))
        }
        val frame = RemoteV2FrameCodec.buildRemoteAppLinkLaunch(uri)
        _emittedFrames.value = (_emittedFrames.value + frame).takeLast(32)
        _connectionState.value = current.copy(activeAppLabel = shortcut.label)
        return Result.success(Unit)
    }

    override suspend fun verifyConnection(): Boolean {
        val current = _connectionState.value as? ConnectionState.Connected ?: return false
        if (simulateStaleSocketOnVerify) {
            simulateStaleSocketOnVerify = false
            _connectionState.value = ConnectionState.Disconnected(
                reason = "Stale socket detected on resume",
                lastDevice = current.device,
            )
            return false
        }
        return true
    }

    override suspend fun disconnect() {
        val last = activeDevice
        _connectionState.value = ConnectionState.Disconnected(
            reason = null,
            lastDevice = last,
        )
    }

    companion object {
        const val REJECTED_TEST_PIN = "000000"
    }
}

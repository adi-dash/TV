package com.aditv.remote.data.remote

import android.content.Context
import android.os.Build
import com.aditv.remote.data.model.AppShortcut
import com.aditv.remote.data.model.ConnectionState
import com.aditv.remote.data.model.RemoteDirection
import com.aditv.remote.data.model.RemoteKeyCode
import com.aditv.remote.data.model.TvDevice
import com.aditv.remote.data.remote.protocol.ClientCertificateStore
import com.aditv.remote.data.remote.protocol.PairingSecretCrypto
import com.aditv.remote.data.remote.protocol.RemoteV2FrameCodec
import com.aditv.remote.data.remote.protocol.findCertificatePinMismatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.security.interfaces.RSAPublicKey
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket

/**
 * Live Android TV Remote Service v2 client over mutual TLS:
 * - Per-host SHA-256 server certificate pinning on remote port 6466 with clean re-pair prompt on mismatch
 * - Bounded exponential reconnect backoff on active session drops
 * - Pairing channel on TLS port 6467 (`PairingRequest` -> `PairingOption` -> `PairingConfiguration` -> `PairingSecret`)
 * - Remote command channel on TLS port 6466 (`RemoteConfigure` -> `RemoteSetActive` -> `RemoteKeyInject` / IME / AppLink)
 */
class AndroidTvRemoteV2Client(
    context: Context,
    private val persistence: PairedDevicePersistence,
    private val onDevicePaired: suspend (TvDevice) -> Unit = {},
    private val networkMonitor: NetworkConnectivityMonitor = AndroidNetworkMonitor(context),
    private val backoffPolicy: ReconnectBackoffPolicy = ReconnectBackoffPolicy(),
) : TvRemoteClient {

    private val certStore = ClientCertificateStore(context.applicationContext)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeMutex = Mutex()

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected())
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private var remoteSocket: SSLSocket? = null
    private var remoteOutput: OutputStream? = null
    private var readerJob: Job? = null
    private var reconnectJob: Job? = null

    private var pairingSocket: SSLSocket? = null
    private var pairingInput: InputStream? = null
    private var pairingOutput: OutputStream? = null
    private var pairingClientKey: RSAPublicKey? = null
    private var pairingServerKey: RSAPublicKey? = null
    private var pairingServerFingerprint: String? = null
    private var pendingDevice: TvDevice? = null

    @Volatile
    private var manualDisconnect = false

    @Volatile
    private var powerOffRequested = false

    @Volatile
    private var autoReconnectEnabled = true

    init {
        ioScope.launch {
            persistence.autoReconnectEnabled.collectLatest { enabled ->
                autoReconnectEnabled = enabled
                if (!enabled) {
                    reconnectJob?.cancel()
                    reconnectJob = null
                    val current = _connectionState.value
                    if (current is ConnectionState.Connecting && current.reconnectAttempt > 0) {
                        _connectionState.value = ConnectionState.Disconnected(
                            reason = "Auto-reconnect disabled",
                            lastDevice = current.device,
                        )
                    }
                }
            }
        }
    }

    override suspend fun connect(device: TvDevice) {
        reconnectJob?.cancel()
        reconnectJob = null
        manualDisconnect = false
        powerOffRequested = false
        closeSockets()
        pendingDevice = device
        _connectionState.value = ConnectionState.Connecting(device)

        withContext(Dispatchers.IO) {
            val expectedPin = persistence.getPinnedFingerprint(device.id, device.host)
            try {
                openRemoteChannel(device, expectedPin)
            } catch (ex: Exception) {
                val pinMismatch = ex.findCertificatePinMismatch()
                if (pinMismatch != null) {
                    closeRemoteSocket()
                    startPairingHandshake(
                        device = device,
                        isCertMismatchRepair = true,
                        notice = CERT_MISMATCH_REPAIR_NOTICE,
                    )
                } else if (ex is SSLHandshakeException || !device.isPaired) {
                    startPairingHandshake(device = device)
                } else {
                    _connectionState.value = ConnectionState.Disconnected(
                        reason = ex.message ?: "Unable to connect to ${device.host}:${device.port}",
                        lastDevice = device,
                    )
                }
            }
        }
    }

    override suspend fun submitPairingPin(pin: String): Result<Unit> = withContext(Dispatchers.IO) {
        val device = pendingDevice
            ?: return@withContext Result.failure(IllegalStateException("No pending TV to pair."))
        val currentRepairFlag = (_connectionState.value as? ConnectionState.PairingRequired)?.isCertMismatchRepair == true
        val clientKey = pairingClientKey
        val serverKey = pairingServerKey
        val pOut = pairingOutput
        val pIn = pairingInput
        if (clientKey == null || serverKey == null || pOut == null || pIn == null) {
            return@withContext Result.failure(IllegalStateException("Pairing session closed. Retry connection."))
        }

        _connectionState.value = ConnectionState.PairingRequired(
            device = device,
            errorMessage = null,
            isSubmitting = true,
            isCertMismatchRepair = currentRepairFlag,
        )

        val secretResult = PairingSecretCrypto.computeAndVerifySecret(
            clientPublicKey = clientKey,
            serverPublicKey = serverKey,
            pin = pin,
        )
        if (secretResult.isFailure) {
            val msg = secretResult.exceptionOrNull()?.message ?: "PIN verification failed"
            _connectionState.value = ConnectionState.PairingRequired(
                device = device,
                errorMessage = msg,
                isSubmitting = false,
                isCertMismatchRepair = currentRepairFlag,
            )
            return@withContext Result.failure(IllegalArgumentException(msg))
        }

        return@withContext try {
            RemoteV2FrameCodec.writeFramedMessage(
                pOut,
                RemoteV2FrameCodec.buildPairingSecret(secretResult.getOrThrow()),
            )
            val ack = RemoteV2FrameCodec.parsePairingResponse(
                RemoteV2FrameCodec.readFramedMessage(pIn),
            )
            if (ack.status != RemoteV2FrameCodec.PAIRING_STATUS_OK || !ack.hasSecretAck) {
                val msg = "TV rejected pairing secret (status ${ack.status})."
                _connectionState.value = ConnectionState.PairingRequired(
                    device = device,
                    errorMessage = msg,
                    isSubmitting = false,
                    isCertMismatchRepair = currentRepairFlag,
                )
                return@withContext Result.failure(IllegalStateException(msg))
            }

            val verifiedFingerprint = pairingServerFingerprint
            closePairingSocket()

            val pairedDevice = device.copy(isPaired = true)
            pendingDevice = pairedDevice
            if (!verifiedFingerprint.isNullOrBlank()) {
                persistence.savePinnedFingerprint(pairedDevice.id, pairedDevice.host, verifiedFingerprint)
            }
            onDevicePaired(pairedDevice)
            openRemoteChannel(pairedDevice, verifiedFingerprint)
            Result.success(Unit)
        } catch (ex: Exception) {
            val msg = ex.message ?: "Pairing handshake failed"
            _connectionState.value = ConnectionState.PairingRequired(
                device = device,
                errorMessage = msg,
                isSubmitting = false,
                isCertMismatchRepair = currentRepairFlag,
            )
            Result.failure(ex)
        }
    }

    override suspend fun sendKey(keyCode: RemoteKeyCode, direction: RemoteDirection) {
        val output = remoteOutput ?: return
        if (keyCode == RemoteKeyCode.POWER && direction != RemoteDirection.END_LONG) {
            powerOffRequested = true
        }
        val payload = RemoteV2FrameCodec.buildRemoteKeyInject(keyCode, direction)
        withContext(Dispatchers.IO) {
            runCatching {
                writeMutex.withLock {
                    RemoteV2FrameCodec.writeFramedMessage(output, payload)
                }
            }.onFailure { ex ->
                handleTransportFailure(ex)
            }
        }
    }

    override suspend fun sendText(text: String): Result<Unit> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter text before sending."))
        }
        val connected = _connectionState.value as? ConnectionState.Connected
            ?: return Result.failure(IllegalStateException("Connect to a TV before sending text."))
        if (!connected.isImeActive) {
            return Result.failure(
                ImeNotActiveException("No text field is active on your TV. Tap Open TV Search or select a text box first."),
            )
        }
        val output = remoteOutput
            ?: return Result.failure(IllegalStateException("Remote socket is disconnected."))
        val payload = RemoteV2FrameCodec.buildRemoteImeBatchEdit(
            text = trimmed,
            imeCounter = connected.imeCounter,
            fieldCounter = connected.fieldCounter,
        )
        return withContext(Dispatchers.IO) {
            runCatching {
                writeMutex.withLock {
                    RemoteV2FrameCodec.writeFramedMessage(output, payload)
                }
            }.onFailure { ex ->
                handleTransportFailure(ex)
            }
        }
    }

    override suspend fun launchApp(shortcut: AppShortcut): Result<Unit> {
        val connected = _connectionState.value as? ConnectionState.Connected
            ?: return Result.failure(IllegalStateException("Connect to a TV before launching apps."))
        val uri = AppShortcut.normalizeAppLaunchUri(shortcut.target)
        if (uri.isEmpty()) {
            return Result.failure(IllegalArgumentException("App shortcut target is empty."))
        }
        val output = remoteOutput
            ?: return Result.failure(IllegalStateException("Remote socket is disconnected."))
        val payload = RemoteV2FrameCodec.buildRemoteAppLinkLaunch(uri)
        return withContext(Dispatchers.IO) {
            runCatching {
                writeMutex.withLock {
                    RemoteV2FrameCodec.writeFramedMessage(output, payload)
                }
                val latest = _connectionState.value as? ConnectionState.Connected ?: connected
                _connectionState.value = latest.copy(activeAppLabel = shortcut.label)
            }.onFailure { ex ->
                handleTransportFailure(ex)
            }
        }
    }

    override suspend fun verifyConnection(): Boolean {
        if (_connectionState.value !is ConnectionState.Connected) return false
        val socket = remoteSocket
        val output = remoteOutput
        if (socket == null || output == null || socket.isClosed || !socket.isConnected || socket.isOutputShutdown) {
            handleTransportFailure(IllegalStateException("Remote socket closed while backgrounded"))
            return false
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                writeMutex.withLock {
                    RemoteV2FrameCodec.writeFramedMessage(
                        output,
                        RemoteV2FrameCodec.buildRemotePingResponse(0),
                    )
                }
                true
            }.getOrElse { ex ->
                handleTransportFailure(ex)
                false
            }
        }
    }

    override suspend fun disconnect() {
        manualDisconnect = true
        reconnectJob?.cancel()
        reconnectJob = null
        val last = pendingDevice
        closeSockets()
        _connectionState.value = ConnectionState.Disconnected(
            reason = null,
            lastDevice = last,
        )
    }

    private fun startPairingHandshake(
        device: TvDevice,
        isCertMismatchRepair: Boolean = false,
        notice: String? = null,
    ) {
        closePairingSocket()
        var socket: SSLSocket? = null
        try {
            val tls = certStore.createTlsSessionConfig(expectedServerFingerprint = null)
            socket = (tls.sslContext.socketFactory.createSocket() as SSLSocket).apply {
                soTimeout = PAIRING_SO_TIMEOUT_MS
                connect(InetSocketAddress(device.host, device.pairingPort), CONNECT_TIMEOUT_MS)
                startHandshake()
            }
            val serverKey = tls.getServerPublicKey()
                ?: throw IllegalStateException("TV did not provide an RSA public certificate")
            val serverFingerprint = tls.getServerCertFingerprint()

            val input = socket.inputStream
            val output = socket.outputStream

            RemoteV2FrameCodec.writeFramedMessage(
                output,
                RemoteV2FrameCodec.buildPairingRequest(
                    serviceName = "com.aditv.remote",
                    clientName = Build.MODEL.ifBlank { "ADI TV Remote" },
                ),
            )
            val reqAck = RemoteV2FrameCodec.parsePairingResponse(
                RemoteV2FrameCodec.readFramedMessage(input),
            )
            if (reqAck.status != RemoteV2FrameCodec.PAIRING_STATUS_OK || !reqAck.hasRequestAck) {
                throw IllegalStateException("Pairing request declined (status ${reqAck.status})")
            }

            RemoteV2FrameCodec.writeFramedMessage(
                output,
                RemoteV2FrameCodec.buildPairingOptionHex6(),
            )
            val optResp = RemoteV2FrameCodec.parsePairingResponse(
                RemoteV2FrameCodec.readFramedMessage(input),
            )
            if (optResp.status != RemoteV2FrameCodec.PAIRING_STATUS_OK || !optResp.hasOption) {
                throw IllegalStateException("TV declined HEX-6 pairing option")
            }

            RemoteV2FrameCodec.writeFramedMessage(
                output,
                RemoteV2FrameCodec.buildPairingConfigurationHex6(),
            )
            val cfgAck = RemoteV2FrameCodec.parsePairingResponse(
                RemoteV2FrameCodec.readFramedMessage(input),
            )
            if (cfgAck.status != RemoteV2FrameCodec.PAIRING_STATUS_OK || !cfgAck.hasConfigAck) {
                throw IllegalStateException("TV did not confirm pairing configuration")
            }

            pairingSocket = socket
            pairingInput = input
            pairingOutput = output
            pairingClientKey = tls.clientPublicKey
            pairingServerKey = serverKey
            pairingServerFingerprint = serverFingerprint

            _connectionState.value = ConnectionState.PairingRequired(
                device = device,
                errorMessage = notice,
                isSubmitting = false,
                isCertMismatchRepair = isCertMismatchRepair,
            )
        } catch (ex: Exception) {
            runCatching { socket?.close() }
            closePairingSocket()
            _connectionState.value = ConnectionState.Disconnected(
                reason = ex.message ?: "Unable to reach pairing service at ${device.host}:${device.pairingPort}",
                lastDevice = device,
            )
        }
    }

    private suspend fun openRemoteChannel(
        device: TvDevice,
        expectedFingerprint: String?,
    ) {
        val tls = certStore.createTlsSessionConfig(expectedServerFingerprint = expectedFingerprint)
        val socket = tls.sslContext.socketFactory.createSocket() as SSLSocket
        try {
            socket.soTimeout = REMOTE_READ_TIMEOUT_MS
            socket.connect(InetSocketAddress(device.host, device.port), CONNECT_TIMEOUT_MS)
            socket.startHandshake()

            val actualFingerprint = tls.getServerCertFingerprint()
            if (!ClientCertificateStore.verifyFingerprint(expectedFingerprint, actualFingerprint)) {
                throw com.aditv.remote.data.remote.protocol.CertificatePinMismatchException(
                    expectedFingerprint = expectedFingerprint.orEmpty(),
                    actualFingerprint = actualFingerprint ?: "MISSING",
                )
            }

            val input = socket.inputStream
            val output = socket.outputStream

            writeMutex.withLock {
                RemoteV2FrameCodec.writeFramedMessage(
                    output,
                    RemoteV2FrameCodec.buildRemoteConfigure(
                        model = Build.MODEL.ifBlank { "Pixel" },
                        vendor = Build.MANUFACTURER.ifBlank { "Google" },
                        packageName = "com.aditv.remote",
                        appVersion = "1.0",
                    ),
                )
                RemoteV2FrameCodec.writeFramedMessage(
                    output,
                    RemoteV2FrameCodec.buildRemoteSetActive(),
                )
            }

            remoteSocket = socket
            remoteOutput = output

            val connectedDevice = device.copy(isPaired = true)
            pendingDevice = connectedDevice
            if (expectedFingerprint.isNullOrBlank() && !actualFingerprint.isNullOrBlank()) {
                persistence.savePinnedFingerprint(connectedDevice.id, connectedDevice.host, actualFingerprint)
            }
            _connectionState.value = ConnectionState.Connected(device = connectedDevice)

            readerJob = ioScope.launch {
                listenRemoteFrames(input, output)
            }
        } catch (ex: Exception) {
            runCatching { socket.close() }
            throw ex
        }
    }

    private suspend fun listenRemoteFrames(input: InputStream, output: OutputStream) {
        try {
            while (true) {
                val frame = RemoteV2FrameCodec.readFramedMessage(input)
                when (val incoming = RemoteV2FrameCodec.parseRemoteIncoming(frame)) {
                    is RemoteV2FrameCodec.RemoteIncoming.PingRequest -> {
                        writeMutex.withLock {
                            RemoteV2FrameCodec.writeFramedMessage(
                                output,
                                RemoteV2FrameCodec.buildRemotePingResponse(incoming.val1),
                            )
                        }
                    }
                    is RemoteV2FrameCodec.RemoteIncoming.VolumeUpdate -> {
                        val current = _connectionState.value
                        if (current is ConnectionState.Connected) {
                            _connectionState.value = current.copy(
                                volumeLevel = incoming.level.coerceIn(0, incoming.max.coerceAtLeast(1)),
                                isMuted = incoming.muted,
                            )
                        }
                    }
                    is RemoteV2FrameCodec.RemoteIncoming.ImeFocusUpdate -> {
                        val current = _connectionState.value
                        if (current is ConnectionState.Connected) {
                            _connectionState.value = current.copy(
                                isImeActive = incoming.active,
                                imeCounter = incoming.imeCounter,
                                fieldCounter = incoming.fieldCounter,
                            )
                        }
                    }
                    RemoteV2FrameCodec.RemoteIncoming.ConfigureAckOrOther -> Unit
                }
            }
        } catch (ex: Exception) {
            handleTransportFailure(ex)
        }
    }

    private fun handleTransportFailure(ex: Throwable) {
        val last = pendingDevice
        closeRemoteSocket()

        if (manualDisconnect || powerOffRequested || last == null) {
            if (_connectionState.value !is ConnectionState.PairingRequired) {
                _connectionState.value = ConnectionState.Disconnected(
                    reason = if (powerOffRequested) "${last?.name ?: "TV"} powered off" else null,
                    lastDevice = last,
                )
            }
            return
        }

        val currentState = _connectionState.value
        if (currentState !is ConnectionState.Connected) return
        if (!autoReconnectEnabled || reconnectJob?.isActive == true || backoffPolicy.maxAttempts <= 0) {
            _connectionState.value = ConnectionState.Disconnected(
                reason = ex.message ?: "Connection lost",
                lastDevice = last,
            )
            return
        }

        reconnectJob = ioScope.launch {
            val expectedPin = persistence.getPinnedFingerprint(last.id, last.host)
            for (attemptIndex in 0 until backoffPolicy.maxAttempts) {
                if (manualDisconnect || !autoReconnectEnabled) return@launch

                if (!networkMonitor.isNetworkAvailable.value) {
                    _connectionState.value = ConnectionState.Connecting(
                        device = last,
                        reconnectAttempt = attemptIndex + 1,
                        maxReconnectAttempts = backoffPolicy.maxAttempts,
                        nextRetryDelayMs = 0L,
                        waitingForNetwork = true,
                    )
                    networkMonitor.isNetworkAvailable.first { it }
                    if (manualDisconnect || !autoReconnectEnabled) return@launch
                } else {
                    val delayMs = backoffPolicy.delayForAttempt(attemptIndex)
                    _connectionState.value = ConnectionState.Connecting(
                        device = last,
                        reconnectAttempt = attemptIndex + 1,
                        maxReconnectAttempts = backoffPolicy.maxAttempts,
                        nextRetryDelayMs = delayMs,
                        waitingForNetwork = false,
                    )
                    delay(delayMs)
                    if (manualDisconnect || !autoReconnectEnabled) return@launch
                    if (!networkMonitor.isNetworkAvailable.value) {
                        _connectionState.value = ConnectionState.Connecting(
                            device = last,
                            reconnectAttempt = attemptIndex + 1,
                            maxReconnectAttempts = backoffPolicy.maxAttempts,
                            nextRetryDelayMs = 0L,
                            waitingForNetwork = true,
                        )
                        networkMonitor.isNetworkAvailable.first { it }
                        if (manualDisconnect || !autoReconnectEnabled) return@launch
                    }
                }

                try {
                    openRemoteChannel(last, expectedPin)
                    return@launch
                } catch (retryEx: Exception) {
                    if (retryEx.findCertificatePinMismatch() != null) {
                        closeRemoteSocket()
                        startPairingHandshake(
                            device = last,
                            isCertMismatchRepair = true,
                            notice = CERT_MISMATCH_REPAIR_NOTICE,
                        )
                        return@launch
                    }
                }
            }
            _connectionState.value = ConnectionState.Disconnected(
                reason = "Connection lost after ${backoffPolicy.maxAttempts} reconnect attempts",
                lastDevice = last,
            )
        }
    }

    fun release() {
        reconnectJob?.cancel()
        reconnectJob = null
        networkMonitor.stop()
        closeSockets()
    }

    private fun closeSockets() {
        closeRemoteSocket()
        closePairingSocket()
    }

    private fun closeRemoteSocket() {
        readerJob?.cancel()
        readerJob = null
        runCatching { remoteSocket?.close() }
        remoteSocket = null
        remoteOutput = null
    }

    private fun closePairingSocket() {
        runCatching { pairingSocket?.close() }
        pairingSocket = null
        pairingInput = null
        pairingOutput = null
        pairingClientKey = null
        pairingServerKey = null
        pairingServerFingerprint = null
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 4_000
        private const val PAIRING_SO_TIMEOUT_MS = 30_000
        private const val REMOTE_READ_TIMEOUT_MS = 0
        const val CERT_MISMATCH_REPAIR_NOTICE =
            "TV security certificate changed (e.g., factory reset). Verify the PIN shown on your TV to re-pair."
    }
}

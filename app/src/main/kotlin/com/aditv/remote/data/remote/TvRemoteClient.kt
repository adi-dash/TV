package com.aditv.remote.data.remote

import com.aditv.remote.data.model.AppShortcut
import com.aditv.remote.data.model.ConnectionState
import com.aditv.remote.data.model.RemoteDirection
import com.aditv.remote.data.model.RemoteKeyCode
import com.aditv.remote.data.model.TvDevice
import kotlinx.coroutines.flow.StateFlow

class ImeNotActiveException(message: String) : IllegalStateException(message)

/**
 * Transport interface for pairing and dispatching Android TV Remote Protocol v2 commands.
 */
interface TvRemoteClient {
    val connectionState: StateFlow<ConnectionState>

    suspend fun connect(device: TvDevice)
    suspend fun submitPairingPin(pin: String): Result<Unit>
    suspend fun sendKey(keyCode: RemoteKeyCode, direction: RemoteDirection = RemoteDirection.SHORT)
    suspend fun sendText(text: String): Result<Unit>
    suspend fun launchApp(shortcut: AppShortcut): Result<Unit>
    suspend fun verifyConnection(): Boolean
    suspend fun disconnect()
}

package com.aditv.remote.data.remote

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.TileService
import com.aditv.remote.data.model.ConnectionState
import com.aditv.remote.service.AdiTvRemoteTileService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight process-level session state bridge shared between [com.aditv.remote.ui.remote.RemoteViewModel]
 * and [AdiTvRemoteTileService]. Holds zero sockets or wake locks.
 */
object RemoteSessionRegistry {

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected())
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    fun updateConnectionState(context: Context?, state: ConnectionState) {
        _connectionState.value = state
        if (context != null) {
            runCatching {
                val appContext = context.applicationContext
                TileService.requestListeningState(
                    appContext,
                    ComponentName(appContext, AdiTvRemoteTileService::class.java),
                )
            }
        }
    }
}

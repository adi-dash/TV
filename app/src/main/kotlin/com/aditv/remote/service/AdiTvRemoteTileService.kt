package com.aditv.remote.service

import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.aditv.remote.MainActivity
import com.aditv.remote.R
import com.aditv.remote.data.model.ConnectionState
import com.aditv.remote.data.remote.RemoteSessionRegistry
import com.aditv.remote.data.remote.SavedDevicesStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Android Quick Settings Tile for launching ADI TV Remote and auto-connecting
 * the active or last paired Android TV without holding wake locks or background sockets.
 */
class AdiTvRemoteTileService : TileService() {

    private var listeningScope: CoroutineScope? = null

    override fun onTileAdded() {
        super.onTileAdded()
        renderTile(RemoteSessionRegistry.connectionState.value, fallbackDeviceName = null)
    }

    override fun onStartListening() {
        super.onStartListening()
        listeningScope?.cancel()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        listeningScope = scope

        val store = SavedDevicesStore(applicationContext)
        scope.launch {
            combine(
                RemoteSessionRegistry.connectionState,
                store.savedDevices,
            ) { state, saved ->
                state to saved.firstOrNull()?.name
            }.collect { (state, lastSavedName) ->
                renderTile(state = state, fallbackDeviceName = lastSavedName)
            }
        }
    }

    override fun onStopListening() {
        listeningScope?.cancel()
        listeningScope = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val launchIntent = MainActivity.createQuickLaunchIntent(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                QS_REQUEST_CODE,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(launchIntent)
        }
    }

    private fun renderTile(state: ConnectionState, fallbackDeviceName: String?) {
        val tile = qsTile ?: return
        tile.label = getString(R.string.qs_tile_label)

        val isActiveState = state is ConnectionState.Connected ||
            state is ConnectionState.Connecting ||
            state is ConnectionState.PairingRequired

        tile.state = if (isActiveState) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when (state) {
                is ConnectionState.Connected -> state.device.name
                is ConnectionState.Connecting -> {
                    if (state.reconnectAttempt > 0) "Reconnecting…" else state.device.name
                }
                is ConnectionState.PairingRequired -> "Pairing PIN"
                is ConnectionState.Disconnected -> {
                    state.lastDevice?.name ?: fallbackDeviceName ?: "Tap to connect"
                }
                ConnectionState.Scanning -> "Scanning…"
            }
        }

        tile.updateTile()
    }

    private companion object {
        const val QS_REQUEST_CODE = 4021
    }
}

package com.aditv.remote

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aditv.remote.ui.remote.RemoteEvent
import com.aditv.remote.ui.remote.RemoteScreen
import com.aditv.remote.ui.remote.RemoteViewModel
import com.aditv.remote.ui.theme.AdiTvTheme

class MainActivity : ComponentActivity() {

    private lateinit var remoteViewModel: RemoteViewModel
    private var handledNewIntentOnResume = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        remoteViewModel = ViewModelProvider(
            this,
            RemoteViewModel.provideFactory(applicationContext),
        )[RemoteViewModel::class.java]

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        setContent {
            AdiTvTheme {
                val uiState by remoteViewModel.uiState.collectAsStateWithLifecycle()
                RemoteScreen(
                    uiState = uiState,
                    onEvent = remoteViewModel::onEvent,
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (handledNewIntentOnResume) {
            handledNewIntentOnResume = false
            return
        }
        val fromTile = consumeTileLaunchExtra(intent)
        remoteViewModel.onEvent(RemoteEvent.OnForegroundResume(fromQuickSettingsTile = fromTile))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val fromTile = consumeTileLaunchExtra(intent)
        if (fromTile) {
            handledNewIntentOnResume = true
            remoteViewModel.onEvent(RemoteEvent.OnForegroundResume(fromQuickSettingsTile = true))
        }
    }

    override fun onStop() {
        remoteViewModel.onEvent(RemoteEvent.OnBackgroundPause)
        super.onStop()
    }

    private fun consumeTileLaunchExtra(targetIntent: Intent?): Boolean {
        if (targetIntent == null) return false
        val fromTile = targetIntent.getBooleanExtra(EXTRA_AUTO_CONNECT_FROM_TILE, false)
        if (fromTile) {
            targetIntent.removeExtra(EXTRA_AUTO_CONNECT_FROM_TILE)
        }
        return fromTile
    }

    companion object {
        const val EXTRA_AUTO_CONNECT_FROM_TILE = "com.aditv.remote.EXTRA_AUTO_CONNECT_FROM_TILE"

        fun createQuickLaunchIntent(context: Context): Intent {
            return Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_AUTO_CONNECT_FROM_TILE, true)
            }
        }
    }
}

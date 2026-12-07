package com.aditv.remote.ui.remote

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.aditv.remote.data.model.AppShortcut
import com.aditv.remote.data.model.ConnectionState
import com.aditv.remote.data.model.MacroExecutionState
import com.aditv.remote.data.model.RemoteMacro
import com.aditv.remote.data.model.TvDevice
import com.aditv.remote.ui.theme.AdiTvTheme
import com.aditv.remote.ui.theme.SurfaceContainer

@Preview(
    name = "Compact 360x800",
    widthDp = 360,
    heightDp = 800,
    showBackground = true,
    backgroundColor = 0xFF0B0D10,
)
@Preview(
    name = "Standard 412x915",
    widthDp = 412,
    heightDp = 915,
    showBackground = true,
    backgroundColor = 0xFF0B0D10,
)
annotation class RemoteViewportPreviews

private val previewTv = TvDevice(
    id = "192.168.1.42:6466",
    name = "Living Room Bravia OLED",
    host = "192.168.1.42",
    isPaired = true,
)

@RemoteViewportPreviews
@Composable
fun PreviewConnectedDPad() {
    AdiTvTheme {
        RemoteScreen(
            uiState = RemoteUiState(
                connectionState = ConnectionState.Connected(
                    device = previewTv,
                    volumeLevel = 38,
                    isMuted = false,
                    channelNumber = 14,
                    isImeActive = true,
                    activeAppLabel = "YouTube",
                ),
                appShortcuts = AppShortcut.DEFAULT_SHORTCUTS,
                macros = RemoteMacro.DEFAULT_PRESETS,
                macroExecution = MacroExecutionState(
                    macroId = "preset_home_youtube",
                    macroName = "Home + YouTube",
                    currentStepIndex = 2,
                    totalSteps = 3,
                    currentStepLabel = "350ms",
                ),
                inputMode = InputMode.DPAD,
            ),
            onEvent = {},
        )
    }
}

@RemoteViewportPreviews
@Composable
fun PreviewConnectedTrackpad() {
    AdiTvTheme {
        RemoteScreen(
            uiState = RemoteUiState(
                connectionState = ConnectionState.Connected(
                    device = previewTv,
                    volumeLevel = 26,
                    isMuted = true,
                    channelNumber = 8,
                    activeAppLabel = "Netflix",
                ),
                appShortcuts = AppShortcut.DEFAULT_SHORTCUTS,
                macros = RemoteMacro.DEFAULT_PRESETS,
                inputMode = InputMode.TRACKPAD,
            ),
            onEvent = {},
        )
    }
}

@RemoteViewportPreviews
@Composable
fun PreviewDisconnected() {
    AdiTvTheme {
        RemoteScreen(
            uiState = RemoteUiState(
                connectionState = ConnectionState.Disconnected(
                    reason = "TV unreachable on Wi-Fi",
                    lastDevice = previewTv,
                ),
                autoReconnectEnabled = true,
                appShortcuts = AppShortcut.DEFAULT_SHORTCUTS,
                macros = RemoteMacro.DEFAULT_PRESETS,
                inputMode = InputMode.DPAD,
            ),
            onEvent = {},
        )
    }
}

@RemoteViewportPreviews
@Composable
fun PreviewMacroManagerSheet() {
    AdiTvTheme {
        val sheetState = RemoteUiState(
            connectionState = ConnectionState.Connected(
                device = previewTv,
                activeAppLabel = "YouTube",
            ),
            appShortcuts = AppShortcut.DEFAULT_SHORTCUTS,
            macros = RemoteMacro.DEFAULT_PRESETS,
            macroExecution = MacroExecutionState(
                macroId = "preset_home_youtube",
                macroName = "Home + YouTube",
                currentStepIndex = 2,
                totalSteps = 3,
                currentStepLabel = "350ms",
            ),
        )
        Box(modifier = Modifier.fillMaxSize()) {
            RemoteScreen(uiState = sheetState, onEvent = {})
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.6f)),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Surface(
                    color = SurfaceContainer,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    MacroManagerSheetContent(
                        uiState = sheetState,
                        onEvent = {},
                    )
                }
            }
        }
    }
}

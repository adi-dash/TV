package com.aditv.remote.ui.remote

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Input
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aditv.remote.data.model.ConnectionState
import com.aditv.remote.data.model.MacroExecutionState
import com.aditv.remote.data.model.RemoteKeyCode
import com.aditv.remote.ui.components.CircularDPadDeck
import com.aditv.remote.ui.components.QuickAppLauncherStrip
import com.aditv.remote.ui.components.RockerAndMediaDeck
import com.aditv.remote.ui.components.TactileSurfaceButton
import com.aditv.remote.ui.components.TrackpadGestureCanvas
import com.aditv.remote.ui.theme.CrimsonDanger
import com.aditv.remote.ui.theme.CrimsonDangerSubtle
import com.aditv.remote.ui.theme.ElectricCyan
import com.aditv.remote.ui.theme.ElectricCyanSubtle
import com.aditv.remote.ui.theme.HairlineBorder
import com.aditv.remote.ui.theme.OledCanvas
import com.aditv.remote.ui.theme.SurfaceContainer
import com.aditv.remote.ui.theme.SurfacePressed
import com.aditv.remote.ui.theme.TabularIndicatorStyle
import com.aditv.remote.ui.theme.TextMuted
import com.aditv.remote.ui.theme.TextPrimary
import com.aditv.remote.ui.theme.TextSecondary

/**
 * Single-screen, zero-scroll portrait remote surface on an 8.dp spatial rhythm.
 */
@Composable
fun RemoteScreen(
    uiState: RemoteUiState,
    onEvent: (RemoteEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(OledCanvas)
            .systemBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TopStatusBar(
            uiState = uiState,
            onOpenDiscovery = { onEvent(RemoteEvent.OpenDiscoverySheet) },
            onInputSource = { onEvent(RemoteEvent.SendKey(RemoteKeyCode.TV_INPUT)) },
            onPowerTap = { onEvent(RemoteEvent.RequestPowerOff) },
            onPowerLongPress = { onEvent(RemoteEvent.ConfirmPowerOff) },
        )

        AnimatedVisibility(visible = uiState.connectionState is ConnectionState.Disconnected) {
            DisconnectedAlertBanner(
                reason = uiState.disconnectedError,
                hasTargetDevice = uiState.activeDevice != null,
                autoReconnectEnabled = uiState.autoReconnectEnabled,
                onToggleAutoReconnect = {
                    onEvent(RemoteEvent.SetAutoReconnect(!uiState.autoReconnectEnabled))
                },
                onAction = { onEvent(RemoteEvent.Reconnect) },
            )
        }

        AnimatedVisibility(visible = uiState.isReconnecting) {
            val connecting = uiState.connectingState
            if (connecting != null) {
                ReconnectingAlertBanner(
                    deviceName = connecting.device.name,
                    attempt = connecting.reconnectAttempt,
                    maxAttempts = connecting.maxReconnectAttempts,
                    nextRetryDelayMs = connecting.nextRetryDelayMs,
                    waitingForNetwork = connecting.waitingForNetwork,
                    onCancel = { onEvent(RemoteEvent.Disconnect) },
                )
            }
        }

        AnimatedVisibility(visible = uiState.macroExecution != null) {
            val exec = uiState.macroExecution
            if (exec != null) {
                MacroProgressBanner(
                    execution = exec,
                    onCancel = { onEvent(RemoteEvent.CancelMacro) },
                )
            }
        }

        // Primary Navigation Deck (~55% weight)
        Column(
            modifier = Modifier
                .weight(0.55f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            InputModeSegmentedToggle(
                selectedMode = uiState.inputMode,
                onSelectMode = { onEvent(RemoteEvent.SelectInputMode(it)) },
            )

            when (uiState.inputMode) {
                InputMode.DPAD -> {
                    CircularDPadDeck(
                        enabled = uiState.isConnected,
                        onSendKey = { key -> onEvent(RemoteEvent.SendKey(key)) },
                        modifier = Modifier.weight(1f),
                    )
                }
                InputMode.TRACKPAD -> {
                    TrackpadGestureCanvas(
                        enabled = uiState.isConnected,
                        onSendKey = { key -> onEvent(RemoteEvent.SendKey(key)) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Quick App & Macro Launcher Strip (single horizontal row directly above rocker deck)
        QuickAppLauncherStrip(
            shortcuts = uiState.appShortcuts,
            activeAppLabel = uiState.activeAppLabel,
            macroCount = uiState.macros.size,
            isMacroRunning = uiState.macroExecution != null,
            enabled = uiState.isConnected,
            onLaunchApp = { shortcut -> onEvent(RemoteEvent.LaunchApp(shortcut)) },
            onOpenLauncherSheet = { onEvent(RemoteEvent.OpenAppLauncherSheet) },
            onOpenMacroSheet = { onEvent(RemoteEvent.OpenMacroSheet) },
        )

        // Rocker & Media Deck (~30% weight)
        RockerAndMediaDeck(
            enabled = uiState.isConnected,
            volumeLevel = uiState.volumeLevel,
            isMuted = uiState.isMuted,
            channelNumber = uiState.channelNumber,
            onSendKey = { key -> onEvent(RemoteEvent.SendKey(key)) },
            onOpenKeyboard = { onEvent(RemoteEvent.OpenKeyboardSheet) },
            modifier = Modifier.weight(0.30f),
        )
    }

    if (uiState.isDiscoverySheetOpen) {
        DeviceDiscoverySheet(uiState = uiState, onEvent = onEvent)
    }

    uiState.pairingState?.let { pairing ->
        PairingPinDialog(
            pairingState = pairing,
            onSubmitPin = { pin -> onEvent(RemoteEvent.SubmitPairingPin(pin)) },
            onCancel = { onEvent(RemoteEvent.CancelPairing) },
        )
    }

    if (uiState.isPowerDialogOpen) {
        PowerConfirmDialog(
            deviceName = uiState.activeDeviceName,
            onConfirm = { onEvent(RemoteEvent.ConfirmPowerOff) },
            onDismiss = { onEvent(RemoteEvent.DismissPowerDialog) },
        )
    }

    if (uiState.isKeyboardSheetOpen) {
        KeyboardInputSheet(
            deviceName = uiState.activeDeviceName,
            isImeActive = uiState.isImeActive,
            imeFeedbackError = uiState.imeFeedbackError,
            onSendText = { text -> onEvent(RemoteEvent.SendText(text)) },
            onClearError = { onEvent(RemoteEvent.ClearImeFeedback) },
            onOpenTvSearch = { onEvent(RemoteEvent.SendKey(RemoteKeyCode.SEARCH)) },
            onDismiss = { onEvent(RemoteEvent.DismissKeyboardSheet) },
        )
    }

    if (uiState.isAppLauncherSheetOpen) {
        QuickAppLauncherSheet(
            uiState = uiState,
            onEvent = onEvent,
        )
    }

    if (uiState.isMacroSheetOpen) {
        MacroManagerSheet(
            uiState = uiState,
            onEvent = onEvent,
        )
    }
}

@Composable
private fun TopStatusBar(
    uiState: RemoteUiState,
    onOpenDiscovery: () -> Unit,
    onInputSource: () -> Unit,
    onPowerTap: () -> Unit,
    onPowerLongPress: () -> Unit,
) {
    val dotColor = when (uiState.connectionState) {
        is ConnectionState.Connected -> ElectricCyan
        is ConnectionState.Connecting,
        is ConnectionState.PairingRequired,
        ConnectionState.Scanning -> ElectricCyan.copy(alpha = 0.55f)
        is ConnectionState.Disconnected -> if (uiState.disconnectedError != null) CrimsonDanger else TextMuted
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Active TV Selector Pill
        TactileSurfaceButton(
            onClick = onOpenDiscovery,
            contentDescription = "Select Android TV device, currently ${uiState.activeDeviceName}",
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .weight(1f)
                .height(48.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Text(
                    text = uiState.activeDeviceName,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // Input Source Button
        TactileSurfaceButton(
            onClick = onInputSource,
            contentDescription = "Switch TV input source",
            shape = CircleShape,
            enabled = uiState.isConnected,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Input,
                contentDescription = null,
                tint = TextPrimary,
                modifier = Modifier.size(20.dp),
            )
        }

        // Isolated Power Button (Crimson #EF4444 tint, tap confirms or long-press triggers immediately)
        TactileSurfaceButton(
            onClick = onPowerTap,
            onLongClick = onPowerLongPress,
            contentDescription = "Power off TV (tap to confirm or long-press)",
            shape = CircleShape,
            enabled = uiState.isConnected,
            containerColor = CrimsonDangerSubtle,
            pressedColor = CrimsonDanger.copy(alpha = 0.28f),
            border = BorderStroke(1.dp, CrimsonDanger.copy(alpha = 0.45f)),
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.PowerSettingsNew,
                contentDescription = null,
                tint = CrimsonDanger,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun DisconnectedAlertBanner(
    reason: String?,
    hasTargetDevice: Boolean,
    autoReconnectEnabled: Boolean,
    onToggleAutoReconnect: () -> Unit,
    onAction: () -> Unit,
) {
    val label = reason ?: if (hasTargetDevice) {
        "Disconnected from TV"
    } else {
        "No TV connected — scan Wi-Fi"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceContainer)
            .border(1.dp, CrimsonDanger.copy(alpha = 0.42f), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.WifiOff,
            contentDescription = null,
            tint = CrimsonDanger,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (autoReconnectEnabled) ElectricCyanSubtle else SurfacePressed,
            border = BorderStroke(
                1.dp,
                if (autoReconnectEnabled) ElectricCyan.copy(alpha = 0.45f) else HairlineBorder,
            ),
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onToggleAutoReconnect),
        ) {
            Text(
                text = if (autoReconnectEnabled) "Auto" else "Manual",
                style = MaterialTheme.typography.labelSmall,
                color = if (autoReconnectEnabled) ElectricCyan else TextMuted,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = CrimsonDangerSubtle,
            border = BorderStroke(1.dp, CrimsonDanger.copy(alpha = 0.45f)),
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onAction),
        ) {
            Text(
                text = if (hasTargetDevice) "Reconnect" else "Find TV",
                style = MaterialTheme.typography.labelMedium,
                color = CrimsonDanger,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun ReconnectingAlertBanner(
    deviceName: String,
    attempt: Int,
    maxAttempts: Int,
    nextRetryDelayMs: Long,
    waitingForNetwork: Boolean,
    onCancel: () -> Unit,
) {
    val statusDetail = if (waitingForNetwork) {
        "Waiting for Wi-Fi…"
    } else if (nextRetryDelayMs > 0L) {
        val secs = (nextRetryDelayMs / 1000L).coerceAtLeast(1L)
        "Retry ${secs}s"
    } else {
        "Connecting"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceContainer)
            .border(1.dp, ElectricCyan.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(ElectricCyan),
        )
        Text(
            text = "$deviceName • $statusDetail",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "$attempt/$maxAttempts",
            style = TabularIndicatorStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
            color = ElectricCyan,
        )
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = SurfacePressed,
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onCancel),
        ) {
            Text(
                text = "Cancel",
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun MacroProgressBanner(
    execution: MacroExecutionState,
    onCancel: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceContainer)
            .border(1.dp, ElectricCyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Bolt,
            contentDescription = null,
            tint = ElectricCyan,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = "${execution.macroName} • ${execution.currentStepLabel}",
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "${execution.currentStepIndex}/${execution.totalSteps}",
            style = TabularIndicatorStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
            color = ElectricCyan,
        )
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = CrimsonDangerSubtle,
            border = BorderStroke(1.dp, CrimsonDanger.copy(alpha = 0.45f)),
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onCancel),
        ) {
            Text(
                text = "Stop",
                style = MaterialTheme.typography.labelMedium,
                color = CrimsonDanger,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
private fun InputModeSegmentedToggle(
    selectedMode: InputMode,
    onSelectMode: (InputMode) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val trackShape = RoundedCornerShape(16.dp)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(trackShape)
            .background(SurfaceContainer, trackShape)
            .border(1.dp, HairlineBorder, trackShape)
            .padding(4.dp),
    ) {
        val segmentWidth = maxWidth / 2f
        val pillOffset by animateDpAsState(
            targetValue = if (selectedMode == InputMode.DPAD) 0.dp else segmentWidth,
            animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
            label = "modePillOffset",
        )

        Box(
            modifier = Modifier
                .offset(x = pillOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(12.dp))
                .background(SurfacePressed)
                .border(1.dp, ElectricCyan.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
        )

        Row(modifier = Modifier.fillMaxSize()) {
            SegmentOption(
                title = "D-Pad",
                selected = selectedMode == InputMode.DPAD,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectMode(InputMode.DPAD)
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            SegmentOption(
                title = "Trackpad",
                selected = selectedMode == InputMode.TRACKPAD,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectMode(InputMode.TRACKPAD)
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun SegmentOption(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) ElectricCyan else TextSecondary,
        )
    }
}

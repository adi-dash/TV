package com.aditv.remote.ui.remote

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aditv.remote.data.model.AppShortcut
import com.aditv.remote.data.model.ConnectionState
import com.aditv.remote.data.model.MacroStep
import com.aditv.remote.data.model.RemoteKeyCode
import com.aditv.remote.data.model.RemoteMacro
import com.aditv.remote.data.model.TransportMode
import com.aditv.remote.data.model.TvDevice
import com.aditv.remote.ui.components.TactileSurfaceButton
import com.aditv.remote.ui.theme.CrimsonDanger
import com.aditv.remote.ui.theme.CrimsonDangerSubtle
import com.aditv.remote.ui.theme.DisabledAlpha
import com.aditv.remote.ui.theme.ElectricCyan
import com.aditv.remote.ui.theme.ElectricCyanSubtle
import com.aditv.remote.ui.theme.HairlineBorder
import com.aditv.remote.ui.theme.OledCanvas
import com.aditv.remote.ui.theme.OnCrimsonDanger
import com.aditv.remote.ui.theme.OnElectricCyan
import com.aditv.remote.ui.theme.SurfaceContainer
import com.aditv.remote.ui.theme.SurfacePressed
import com.aditv.remote.ui.theme.TabularIndicatorStyle
import com.aditv.remote.ui.theme.TabularMonoMetaStyle
import com.aditv.remote.ui.theme.TextMuted
import com.aditv.remote.ui.theme.TextPrimary
import com.aditv.remote.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceDiscoverySheet(
    uiState: RemoteUiState,
    onEvent: (RemoteEvent) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { onEvent(RemoteEvent.DismissDiscoverySheet) },
        sheetState = sheetState,
        containerColor = SurfaceContainer,
        contentColor = TextPrimary,
        dragHandle = null,
    ) {
        DeviceDiscoverySheetContent(
            uiState = uiState,
            onEvent = onEvent,
        )
    }
}

@Composable
fun DeviceDiscoverySheetContent(
    uiState: RemoteUiState,
    onEvent: (RemoteEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDemoMode = uiState.transportMode == TransportMode.LOOPBACK_DEMO

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header row + Demo/Loopback toggle chip + Refresh
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Android TVs",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                Text(
                    text = if (isDemoMode) {
                        "Loopback demo • Offline mode"
                    } else {
                        "mDNS: _androidtvremote2._tcp"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isDemoMode) ElectricCyanSubtle else SurfacePressed,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isDemoMode) ElectricCyan.copy(alpha = 0.5f) else HairlineBorder,
                    ),
                    modifier = Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            val next = if (isDemoMode) TransportMode.LIVE_LAN else TransportMode.LOOPBACK_DEMO
                            onEvent(RemoteEvent.SetTransportMode(next))
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (isDemoMode) ElectricCyan else TextMuted),
                        )
                        Text(
                            text = if (isDemoMode) "Demo On" else "Demo",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isDemoMode) ElectricCyan else TextSecondary,
                        )
                    }
                }

                IconButton(
                    onClick = { onEvent(RemoteEvent.RefreshDiscovery) },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Rescan for Android TVs",
                        tint = ElectricCyan,
                    )
                }
            }
        }

        // Nearby Discovered TVs Section
        SectionLabel(
            title = if (uiState.isScanning) "Nearby TVs (Scanning…)" else "Nearby TVs",
        )

        if (uiState.isScanning && uiState.discoveredDevices.isEmpty()) {
            repeat(2) {
                DiscoverySkeletonRow()
            }
        } else if (uiState.discoveredDevices.isEmpty()) {
            Text(
                text = "No Android TVs found yet. Ensure your phone and TV share the same Wi-Fi, or enter IP:Port below.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp)),
            ) {
                uiState.discoveredDevices.forEachIndexed { index, device ->
                    DeviceRow(
                        device = device,
                        isActive = uiState.activeDevice?.id == device.id && uiState.isConnected,
                        onConnect = { onEvent(RemoteEvent.ConnectDevice(device)) },
                        onForget = null,
                    )
                    if (index < uiState.discoveredDevices.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = HairlineBorder)
                    }
                }
            }
        }

        // Saved Paired TVs Section
        if (uiState.savedDevices.isNotEmpty()) {
            SectionLabel(title = "Saved Paired TVs")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp)),
            ) {
                uiState.savedDevices.forEachIndexed { index, device ->
                    DeviceRow(
                        device = device,
                        isActive = uiState.activeDevice?.id == device.id && uiState.isConnected,
                        onConnect = { onEvent(RemoteEvent.ConnectDevice(device)) },
                        onForget = { onEvent(RemoteEvent.ForgetSavedDevice(device.id)) },
                    )
                    if (index < uiState.savedDevices.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = HairlineBorder)
                    }
                }
            }
        }

        // Auto-Reconnect Policy Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(OledCanvas)
                .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
                .clickable { onEvent(RemoteEvent.SetAutoReconnect(!uiState.autoReconnectEnabled)) }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Auto-Reconnect",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                )
                Text(
                    text = "Retry 1s → 8s on Wi-Fi drops",
                    style = TabularMonoMetaStyle,
                    color = TextMuted,
                )
            }
            Switch(
                checked = uiState.autoReconnectEnabled,
                onCheckedChange = { onEvent(RemoteEvent.SetAutoReconnect(it)) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = OnElectricCyan,
                    checkedTrackColor = ElectricCyan,
                    uncheckedThumbColor = TextSecondary,
                    uncheckedTrackColor = SurfacePressed,
                    uncheckedBorderColor = HairlineBorder,
                ),
            )
        }

        // Manual IP:Port Fallback
        SectionLabel(title = "Manual IP:Port")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = uiState.manualHostInput,
                onValueChange = { onEvent(RemoteEvent.UpdateManualHost(it)) },
                placeholder = {
                    Text("192.168.1.50", style = TabularMonoMetaStyle, color = TextMuted)
                },
                textStyle = TabularMonoMetaStyle.copy(color = TextPrimary),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Next,
                ),
                colors = oledTextFieldColors(),
                modifier = Modifier.weight(1.8f),
            )
            OutlinedTextField(
                value = uiState.manualPortInput,
                onValueChange = { onEvent(RemoteEvent.UpdateManualPort(it)) },
                placeholder = {
                    Text("6466", style = TabularMonoMetaStyle, color = TextMuted)
                },
                textStyle = TabularMonoMetaStyle.copy(color = TextPrimary),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { onEvent(RemoteEvent.ConnectManual) }),
                colors = oledTextFieldColors(),
                modifier = Modifier.weight(0.9f),
            )
        }

        uiState.manualInputError?.let { err ->
            Text(
                text = err,
                style = MaterialTheme.typography.bodyMedium,
                color = CrimsonDanger,
            )
        }

        Button(
            onClick = { onEvent(RemoteEvent.ConnectManual) },
            colors = ButtonDefaults.buttonColors(
                containerColor = ElectricCyan,
                contentColor = OnElectricCyan,
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Text(
                text = "Connect Manually",
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun SectionLabel(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = TextMuted,
    )
}

@Composable
private fun DiscoverySkeletonRow() {
    val transition = rememberInfiniteTransition(label = "scanShimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.06f,
        targetValue = 0.16f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "shimmerAlpha",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = alpha * 0.4f))
            .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = alpha)),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White.copy(alpha = alpha)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.35f)
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.White.copy(alpha = alpha * 0.8f)),
            )
        }
    }
}

@Composable
private fun DeviceRow(
    device: TvDevice,
    isActive: Boolean,
    onConnect: () -> Unit,
    onForget: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .background(if (isActive) ElectricCyanSubtle else OledCanvas)
            .clickable(onClick = onConnect)
            .padding(start = 14.dp, end = if (onForget != null) 4.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = if (device.isSimulated) Icons.Rounded.Cast else Icons.Rounded.Tv,
            contentDescription = null,
            tint = if (isActive) ElectricCyan else TextSecondary,
            modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = device.name,
                style = MaterialTheme.typography.titleSmall,
                color = if (isActive) ElectricCyan else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append(device.endpointLabel)
                    if (device.isPaired) append(" • Paired")
                    if (device.isSimulated) append(" • Demo")
                },
                style = TabularMonoMetaStyle,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isActive) {
            Text(
                text = "Connected",
                style = MaterialTheme.typography.labelMedium,
                color = ElectricCyan,
            )
        }
        if (onForget != null) {
            IconButton(
                onClick = onForget,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Forget ${device.name}",
                    tint = TextMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
fun PairingPinDialog(
    pairingState: ConnectionState.PairingRequired,
    onSubmitPin: (String) -> Unit,
    onCancel: () -> Unit,
) {
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false),
    ) {
        PairingPinDialogContent(
            pairingState = pairingState,
            onSubmitPin = onSubmitPin,
            onCancel = onCancel,
        )
    }
}

@Composable
fun PairingPinDialogContent(
    pairingState: ConnectionState.PairingRequired,
    onSubmitPin: (String) -> Unit,
    onCancel: () -> Unit,
    initialPin: String = "",
    modifier: Modifier = Modifier,
) {
    var pinText by remember(pairingState.device.id, initialPin) {
        mutableStateOf(initialPin.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }.take(6))
    }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = SurfaceContainer,
        border = BorderStroke(1.dp, HairlineBorder),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (pairingState.isCertMismatchRepair) "Re-Pair Required" else "Pair with TV",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    Text(
                        text = pairingState.device.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cancel pairing",
                        tint = TextSecondary,
                    )
                }
            }

            Text(
                text = "Enter the 6-character hex code shown on your TV screen.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )

            // Focused 6-slot hex PIN input
            BasicTextField(
                value = pinText,
                onValueChange = { raw ->
                    pinText = raw.uppercase()
                        .filter { it in '0'..'9' || it in 'A'..'F' }
                        .take(6)
                },
                singleLine = true,
                enabled = !pairingState.isSubmitting,
                cursorBrush = SolidColor(ElectricCyan),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (pinText.length == 6 && !pairingState.isSubmitting) {
                            onSubmitPin(pinText)
                        }
                    },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                decorationBox = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        repeat(6) { index ->
                            val ch = pinText.getOrNull(index)?.toString() ?: ""
                            val isFocusedSlot = index == pinText.length.coerceAtMost(5)
                            val borderColor = when {
                                pairingState.errorMessage != null -> CrimsonDanger.copy(alpha = 0.7f)
                                isFocusedSlot -> ElectricCyan
                                else -> HairlineBorder
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(OledCanvas)
                                    .border(1.dp, borderColor, RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = ch,
                                    style = TabularMonoMetaStyle.copy(
                                        fontSize = MaterialTheme.typography.titleMedium.fontSize,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = TextPrimary,
                                )
                            }
                        }
                    }
                },
            )

            pairingState.errorMessage?.let { err ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(CrimsonDangerSubtle)
                        .border(1.dp, CrimsonDanger.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (pairingState.isCertMismatchRepair) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = "Certificate mismatch warning",
                            tint = CrimsonDanger,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CrimsonDanger,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    border = BorderStroke(1.dp, HairlineBorder),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Text("Cancel", color = TextSecondary)
                }

                Button(
                    onClick = { onSubmitPin(pinText) },
                    enabled = pinText.length == 6 && !pairingState.isSubmitting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = OnElectricCyan,
                        disabledContainerColor = SurfacePressed,
                        disabledContentColor = TextMuted,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    if (pairingState.isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = OnElectricCyan,
                        )
                    } else {
                        Text(
                            text = when {
                                pairingState.isCertMismatchRepair -> "Re-Pair"
                                pairingState.errorMessage != null -> "Retry Pair"
                                else -> "Pair"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PowerConfirmDialog(
    deviceName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = SurfaceContainer,
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PowerSettingsNew,
                        contentDescription = null,
                        tint = CrimsonDanger,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        text = "Power Off TV?",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                }
                Text(
                    text = "Send standby/power command to $deviceName. Tip: Long-press the Power button next time to skip this prompt.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        border = BorderStroke(1.dp, HairlineBorder),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Text("Cancel", color = TextSecondary)
                    }
                    Button(
                        onClick = onConfirm,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CrimsonDanger,
                            contentColor = OnCrimsonDanger,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Text("Power Off", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeyboardInputSheet(
    deviceName: String,
    isImeActive: Boolean,
    imeFeedbackError: String?,
    onSendText: (String) -> Unit,
    onClearError: () -> Unit,
    onOpenTvSearch: () -> Unit,
    onDismiss: () -> Unit,
) {
    var input by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val trimmed = input.trim()

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SurfaceContainer,
        contentColor = TextPrimary,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Send Text to $deviceName",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (isImeActive) ElectricCyan else TextMuted),
                        )
                        Text(
                            text = if (isImeActive) "TV input field active" else "No TV input field active",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isImeActive) ElectricCyan else TextSecondary,
                        )
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Close", color = TextSecondary)
                }
            }

            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it
                    if (imeFeedbackError != null) onClearError()
                },
                placeholder = { Text("Search movies, apps, or type text…", color = TextMuted) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (trimmed.isNotEmpty()) {
                            onSendText(trimmed)
                        }
                    },
                ),
                colors = oledTextFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )

            imeFeedbackError?.let { errorMsg ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(CrimsonDangerSubtle)
                        .border(1.dp, CrimsonDanger.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = errorMsg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CrimsonDanger,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onOpenTvSearch,
                    border = BorderStroke(1.dp, HairlineBorder),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open TV Search", color = TextPrimary, maxLines = 1)
                }

                Button(
                    onClick = { onSendText(trimmed) },
                    enabled = trimmed.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = OnElectricCyan,
                        disabledContainerColor = SurfacePressed,
                        disabledContentColor = TextMuted,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Text("Send to TV", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAppLauncherSheet(
    uiState: RemoteUiState,
    onEvent: (RemoteEvent) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { onEvent(RemoteEvent.DismissAppLauncherSheet) },
        sheetState = sheetState,
        containerColor = SurfaceContainer,
        contentColor = TextPrimary,
        dragHandle = null,
    ) {
        QuickAppLauncherSheetContent(
            uiState = uiState,
            onEvent = onEvent,
        )
    }
}

@Composable
fun QuickAppLauncherSheetContent(
    uiState: RemoteUiState,
    onEvent: (RemoteEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    var customLabel by remember { mutableStateOf("") }
    var customTarget by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Apps,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Quick Apps",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(SurfacePressed)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = uiState.appShortcuts.size.toString(),
                        style = TabularIndicatorStyle,
                        color = ElectricCyan,
                    )
                }
            }

            TactileSurfaceButton(
                onClick = { onEvent(RemoteEvent.SendKey(RemoteKeyCode.SEARCH)) },
                contentDescription = "Open TV Search",
                shape = RoundedCornerShape(12.dp),
                enabled = uiState.isConnected,
                minHeight = 44.dp,
                containerColor = SurfacePressed,
                modifier = Modifier.height(44.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "TV Search",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                    )
                }
            }
        }

        if (uiState.appShortcuts.isEmpty()) {
            Text(
                text = "No app shortcuts saved. Add a streaming app package or deep link below.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp)),
            ) {
                uiState.appShortcuts.forEachIndexed { index, shortcut ->
                    ShortcutRow(
                        index = index + 1,
                        shortcut = shortcut,
                        isActive = uiState.isConnected && uiState.activeAppLabel == shortcut.label,
                        launchEnabled = uiState.isConnected,
                        onLaunch = { onEvent(RemoteEvent.LaunchApp(shortcut)) },
                        onRemove = { onEvent(RemoteEvent.RemoveAppShortcut(shortcut.id)) },
                    )
                    if (index < uiState.appShortcuts.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = HairlineBorder)
                    }
                }
            }
        }

        SectionLabel(title = "Add Custom Shortcut")
        OutlinedTextField(
            value = customLabel,
            onValueChange = { customLabel = it },
            placeholder = { Text("App Label (e.g., Disney+)", color = TextMuted) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            colors = oledTextFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = customTarget,
            onValueChange = { customTarget = it },
            placeholder = {
                Text("Package or URI (e.g., com.disney.disneyplus)", style = TabularMonoMetaStyle, color = TextMuted)
            },
            textStyle = TabularMonoMetaStyle.copy(color = TextPrimary),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(
                onDone = {
                    onEvent(RemoteEvent.AddAppShortcut(customLabel, customTarget))
                    if (customLabel.isNotBlank() && customTarget.isNotBlank()) {
                        customLabel = ""
                        customTarget = ""
                    }
                },
            ),
            colors = oledTextFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )

        uiState.shortcutInputError?.let { err ->
            Text(
                text = err,
                style = MaterialTheme.typography.bodyMedium,
                color = CrimsonDanger,
            )
        }

        Button(
            onClick = {
                onEvent(RemoteEvent.AddAppShortcut(customLabel, customTarget))
                if (customLabel.isNotBlank() && customTarget.isNotBlank()) {
                    customLabel = ""
                    customTarget = ""
                }
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = ElectricCyan,
                contentColor = OnElectricCyan,
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Text("Add Shortcut", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun ShortcutRow(
    index: Int,
    shortcut: AppShortcut,
    isActive: Boolean,
    launchEnabled: Boolean,
    onLaunch: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .background(if (isActive) ElectricCyanSubtle else OledCanvas)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .alpha(if (launchEnabled) 1f else DisabledAlpha)
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = launchEnabled, onClick = onLaunch)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isActive) ElectricCyanSubtle else SurfacePressed),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = index.toString().padStart(2, '0'),
                    style = TabularIndicatorStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                    color = if (isActive) ElectricCyan else TextSecondary,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = shortcut.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isActive) ElectricCyan else TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = shortcut.target,
                    style = TabularMonoMetaStyle,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        IconButton(
            onClick = onRemove,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Remove ${shortcut.label} shortcut",
                tint = TextMuted,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MacroManagerSheet(
    uiState: RemoteUiState,
    onEvent: (RemoteEvent) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { onEvent(RemoteEvent.DismissMacroSheet) },
        sheetState = sheetState,
        containerColor = SurfaceContainer,
        contentColor = TextPrimary,
        dragHandle = null,
    ) {
        MacroManagerSheetContent(
            uiState = uiState,
            onEvent = onEvent,
        )
    }
}

@Composable
fun MacroManagerSheetContent(
    uiState: RemoteUiState,
    onEvent: (RemoteEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    var editingMacroId by remember { mutableStateOf<String?>(null) }
    var isEditorOpen by remember { mutableStateOf(false) }
    var draftName by remember { mutableStateOf("") }
    var draftWakeCapable by remember { mutableStateOf(false) }
    var draftSteps by remember { mutableStateOf<List<MacroStep>>(emptyList()) }

    fun openNewEditor() {
        editingMacroId = null
        draftName = ""
        draftWakeCapable = false
        draftSteps = listOf(MacroStep.KeyStep(RemoteKeyCode.HOME))
        isEditorOpen = true
        onEvent(RemoteEvent.ClearMacroFeedback)
    }

    fun openEditEditor(macro: RemoteMacro) {
        editingMacroId = macro.id
        draftName = macro.name
        draftWakeCapable = macro.isWakeCapable
        draftSteps = macro.steps
        isEditorOpen = true
        onEvent(RemoteEvent.ClearMacroFeedback)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Macros",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(SurfacePressed)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = uiState.macros.size.toString(),
                        style = TabularIndicatorStyle,
                        color = ElectricCyan,
                    )
                }
            }

            TactileSurfaceButton(
                onClick = {
                    if (isEditorOpen) {
                        isEditorOpen = false
                        onEvent(RemoteEvent.ClearMacroFeedback)
                    } else {
                        openNewEditor()
                    }
                },
                contentDescription = if (isEditorOpen) "Close macro editor" else "Create new macro",
                shape = RoundedCornerShape(12.dp),
                minHeight = 44.dp,
                containerColor = if (isEditorOpen) SurfacePressed else ElectricCyanSubtle,
                border = BorderStroke(1.dp, if (isEditorOpen) HairlineBorder else ElectricCyan.copy(alpha = 0.45f)),
                modifier = Modifier.height(44.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = if (isEditorOpen) Icons.Rounded.Close else Icons.Rounded.Add,
                        contentDescription = null,
                        tint = if (isEditorOpen) TextSecondary else ElectricCyan,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (isEditorOpen) "Close Editor" else "New Macro",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isEditorOpen) TextPrimary else ElectricCyan,
                    )
                }
            }
        }

        uiState.macroFeedbackError?.let { errorMsg ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(CrimsonDangerSubtle)
                    .border(1.dp, CrimsonDanger.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = errorMsg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CrimsonDanger,
                )
            }
        }

        if (isEditorOpen) {
            MacroEditorSection(
                isEditing = editingMacroId != null,
                name = draftName,
                wakeCapable = draftWakeCapable,
                steps = draftSteps,
                shortcuts = uiState.appShortcuts,
                onNameChange = {
                    draftName = it
                    onEvent(RemoteEvent.ClearMacroFeedback)
                },
                onToggleWake = { draftWakeCapable = !draftWakeCapable },
                onAddStep = { draftSteps = draftSteps + it },
                onMoveStepUp = { idx ->
                    if (idx > 0) {
                        draftSteps = draftSteps.toMutableList().apply {
                            val item = removeAt(idx)
                            add(idx - 1, item)
                        }
                    }
                },
                onMoveStepDown = { idx ->
                    if (idx < draftSteps.lastIndex) {
                        draftSteps = draftSteps.toMutableList().apply {
                            val item = removeAt(idx)
                            add(idx + 1, item)
                        }
                    }
                },
                onRemoveStep = { idx ->
                    draftSteps = draftSteps.filterIndexed { i, _ -> i != idx }
                },
                onSave = {
                    val slug = draftName.trim().lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "macro" }
                    val id = editingMacroId ?: "macro_${slug}_${System.currentTimeMillis()}"
                    onEvent(
                        RemoteEvent.SaveMacro(
                            RemoteMacro(
                                id = id,
                                name = draftName,
                                steps = draftSteps,
                                isWakeCapable = draftWakeCapable,
                                isPreset = false,
                            ),
                        ),
                    )
                    if (draftName.isNotBlank() && draftSteps.isNotEmpty()) {
                        isEditorOpen = false
                    }
                },
            )
        }

        if (uiState.macros.isEmpty()) {
            Text(
                text = "No macros saved yet. Tap New Macro to chain keys, delays, and app launches.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp)),
            ) {
                uiState.macros.forEachIndexed { index, macro ->
                    val exec = uiState.macroExecution
                    val isRunningThis = exec != null && exec.macroId == macro.id
                    val canTrigger = uiState.isConnected || (macro.isWakeCapable && uiState.hasWakeTarget) || isRunningThis
                    MacroRow(
                        macro = macro,
                        isRunning = isRunningThis,
                        runningStepText = if (isRunningThis) {
                            "${exec.currentStepIndex}/${exec.totalSteps}"
                        } else {
                            val count = macro.steps.size
                            "$count ${if (count == 1) "step" else "steps"}"
                        },
                        runEnabled = canTrigger,
                        onRunOrStop = {
                            if (isRunningThis) {
                                onEvent(RemoteEvent.CancelMacro)
                            } else {
                                onEvent(RemoteEvent.RunMacro(macro))
                            }
                        },
                        onEdit = { openEditEditor(macro) },
                        onDelete = { onEvent(RemoteEvent.DeleteMacro(macro.id)) },
                    )
                    if (index < uiState.macros.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = HairlineBorder)
                    }
                }
            }
        }
    }
}

@Composable
private fun MacroRow(
    macro: RemoteMacro,
    isRunning: Boolean,
    runningStepText: String,
    runEnabled: Boolean,
    onRunOrStop: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val chainSummary = macro.steps.joinToString(separator = " → ") { it.summaryLabel() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isRunning) ElectricCyanSubtle else OledCanvas)
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TactileSurfaceButton(
            onClick = onRunOrStop,
            contentDescription = if (isRunning) "Stop ${macro.name}" else "Run ${macro.name}",
            shape = CircleShape,
            enabled = runEnabled,
            minHeight = 44.dp,
            containerColor = if (isRunning) CrimsonDangerSubtle else SurfacePressed,
            border = BorderStroke(
                width = 1.dp,
                color = if (isRunning) CrimsonDanger.copy(alpha = 0.5f) else ElectricCyan.copy(alpha = 0.35f),
            ),
            modifier = Modifier.size(44.dp),
        ) {
            Icon(
                imageVector = if (isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = if (isRunning) CrimsonDanger else ElectricCyan,
                modifier = Modifier.size(20.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = macro.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isRunning) ElectricCyan else TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (macro.isWakeCapable) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(ElectricCyanSubtle)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = "Wake",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                        )
                    }
                }
                Text(
                    text = runningStepText,
                    style = TabularMonoMetaStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                    color = if (isRunning) ElectricCyan else TextMuted,
                )
            }
            Text(
                text = chainSummary,
                style = TabularMonoMetaStyle,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        IconButton(
            onClick = onEdit,
            modifier = Modifier.size(width = 40.dp, height = 48.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = "Edit ${macro.name}",
                tint = TextSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(width = 40.dp, height = 48.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Delete ${macro.name}",
                tint = TextMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun MacroEditorSection(
    isEditing: Boolean,
    name: String,
    wakeCapable: Boolean,
    steps: List<MacroStep>,
    shortcuts: List<AppShortcut>,
    onNameChange: (String) -> Unit,
    onToggleWake: () -> Unit,
    onAddStep: (MacroStep) -> Unit,
    onMoveStepUp: (Int) -> Unit,
    onMoveStepDown: (Int) -> Unit,
    onRemoveStep: (Int) -> Unit,
    onSave: () -> Unit,
) {
    var repeatCount by remember { mutableIntStateOf(1) }
    var customAppTarget by remember { mutableStateOf("") }

    val quickKeys = listOf(
        RemoteKeyCode.HOME,
        RemoteKeyCode.BACK,
        RemoteKeyCode.POWER,
        RemoteKeyCode.VOLUME_UP,
        RemoteKeyCode.VOLUME_DOWN,
        RemoteKeyCode.VOLUME_MUTE,
        RemoteKeyCode.MEDIA_PLAY_PAUSE,
        RemoteKeyCode.SEARCH,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(OledCanvas)
            .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionLabel(title = if (isEditing) "Edit Macro" else "New Macro")

        OutlinedTextField(
            value = name,
            onValueChange = onNameChange,
            placeholder = { Text("Macro Name (e.g., Movie Night)", color = TextMuted) },
            singleLine = true,
            colors = oledTextFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(SurfaceContainer)
                .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
                .clickable(onClick = onToggleWake)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Wake-capable",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                )
                Text(
                    text = "Auto-connects saved TV when disconnected",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted,
                )
            }
            Switch(
                checked = wakeCapable,
                onCheckedChange = { onToggleWake() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = OnElectricCyan,
                    checkedTrackColor = ElectricCyan,
                    uncheckedThumbColor = TextSecondary,
                    uncheckedTrackColor = SurfacePressed,
                    uncheckedBorderColor = HairlineBorder,
                ),
            )
        }

        // Ordered Steps List with Move Up / Move Down / Remove
        SectionLabel(title = "Steps (${steps.size})")
        if (steps.isEmpty()) {
            Text(
                text = "Tap a key, delay, or app below to append steps.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                steps.forEachIndexed { idx, step ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(SurfaceContainer)
                            .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
                            .padding(start = 10.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = (idx + 1).toString().padStart(2, '0'),
                            style = TabularMonoMetaStyle,
                            color = ElectricCyan,
                        )
                        Text(
                            text = step.summaryLabel(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { onMoveStepUp(idx) },
                            enabled = idx > 0,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowUpward,
                                contentDescription = "Move step ${idx + 1} up",
                                tint = if (idx > 0) TextSecondary else TextMuted.copy(alpha = 0.4f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        IconButton(
                            onClick = { onMoveStepDown(idx) },
                            enabled = idx < steps.lastIndex,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowDownward,
                                contentDescription = "Move step ${idx + 1} down",
                                tint = if (idx < steps.lastIndex) TextSecondary else TextMuted.copy(alpha = 0.4f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        IconButton(
                            onClick = { onRemoveStep(idx) },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove step ${idx + 1}",
                                tint = CrimsonDanger,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        // Key Step Picker + Repeat Count
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SectionLabel(title = "Add Key Step")
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(1, 2, 3, 5).forEach { rep ->
                    val selected = repeatCount == rep
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) ElectricCyanSubtle else SurfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (selected) ElectricCyan.copy(alpha = 0.5f) else HairlineBorder,
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { repeatCount = rep },
                    ) {
                        Text(
                            text = "${rep}×",
                            style = TabularIndicatorStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                            color = if (selected) ElectricCyan else TextSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(quickKeys) { key ->
                MacroChipButton(
                    label = key.label,
                    onClick = { onAddStep(MacroStep.KeyStep(key, repeatCount = repeatCount)) },
                )
            }
        }

        // Delay Step Picker
        SectionLabel(title = "Add Delay")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf(150L, 350L, 500L, 1000L)) { ms ->
                MacroChipButton(
                    label = "${ms}ms",
                    isTabular = true,
                    onClick = { onAddStep(MacroStep.DelayStep(ms)) },
                )
            }
        }

        // App Launch Step Picker
        SectionLabel(title = "Add App Launch")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(shortcuts, key = { it.id }) { app ->
                MacroChipButton(
                    label = app.label,
                    onClick = { onAddStep(MacroStep.AppLinkStep(target = app.target, label = app.label)) },
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = customAppTarget,
                onValueChange = { customAppTarget = it },
                placeholder = {
                    Text("Custom package or URI", style = TabularMonoMetaStyle, color = TextMuted)
                },
                textStyle = TabularMonoMetaStyle.copy(color = TextPrimary),
                singleLine = true,
                colors = oledTextFieldColors(),
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = {
                    val trimmed = customAppTarget.trim()
                    if (trimmed.isNotEmpty()) {
                        onAddStep(MacroStep.AppLinkStep(target = trimmed))
                        customAppTarget = ""
                    }
                },
                border = BorderStroke(1.dp, HairlineBorder),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(48.dp),
            ) {
                Text("Add App", color = ElectricCyan)
            }
        }

        Button(
            onClick = onSave,
            colors = ButtonDefaults.buttonColors(
                containerColor = ElectricCyan,
                contentColor = OnElectricCyan,
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Text(
                text = if (isEditing) "Update Macro" else "Save Macro",
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun MacroChipButton(
    label: String,
    isTabular: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = SurfaceContainer,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = if (isTabular) TabularMonoMetaStyle else MaterialTheme.typography.labelMedium,
            color = TextPrimary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun oledTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedContainerColor = OledCanvas,
    unfocusedContainerColor = OledCanvas,
    focusedBorderColor = ElectricCyan,
    unfocusedBorderColor = HairlineBorder,
    cursorColor = ElectricCyan,
)

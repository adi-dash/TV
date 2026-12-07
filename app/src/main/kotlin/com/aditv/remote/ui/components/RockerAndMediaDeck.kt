package com.aditv.remote.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.aditv.remote.data.model.RemoteKeyCode
import com.aditv.remote.ui.theme.DisabledAlpha
import com.aditv.remote.ui.theme.ElectricCyan
import com.aditv.remote.ui.theme.ElectricCyanSubtle
import com.aditv.remote.ui.theme.HairlineBorder
import com.aditv.remote.ui.theme.SurfaceContainer
import com.aditv.remote.ui.theme.TabularIndicatorStyle
import com.aditv.remote.ui.theme.TextMuted
import com.aditv.remote.ui.theme.TextPrimary
import com.aditv.remote.ui.theme.TextSecondary

/**
 * Bottom 30% thumb-zone deck:
 * - Left: Volume +/- capsule rocker with press-and-hold repeat + tnum readout
 * - Center: Mute, Play/Pause, Keyboard sheet trigger
 * - Right: Channel/Page +/- capsule rocker with press-and-hold repeat + tnum badge
 */
@Composable
fun RockerAndMediaDeck(
    enabled: Boolean,
    volumeLevel: Int,
    isMuted: Boolean,
    channelNumber: Int,
    onSendKey: (RemoteKeyCode) -> Unit,
    onOpenKeyboard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VerticalCapsuleRocker(
            topIcon = Icons.Rounded.Add,
            bottomIcon = Icons.Rounded.Remove,
            topDescription = "Volume up",
            bottomDescription = "Volume down",
            label = "VOL",
            readout = if (isMuted) "MUTE" else volumeLevel.toString(),
            highlightReadout = isMuted,
            enabled = enabled,
            onTopTrigger = { onSendKey(RemoteKeyCode.VOLUME_UP) },
            onBottomTrigger = { onSendKey(RemoteKeyCode.VOLUME_DOWN) },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TactileSurfaceButton(
                onClick = { onSendKey(RemoteKeyCode.VOLUME_MUTE) },
                contentDescription = if (isMuted) "Unmute TV audio" else "Mute TV audio",
                shape = RoundedCornerShape(16.dp),
                enabled = enabled,
                containerColor = if (isMuted && enabled) ElectricCyanSubtle else SurfaceContainer,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isMuted && enabled) ElectricCyan.copy(alpha = 0.45f) else HairlineBorder,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                Icon(
                    imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = null,
                    tint = if (isMuted && enabled) ElectricCyan else TextPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }

            TactileSurfaceButton(
                onClick = { onSendKey(RemoteKeyCode.MEDIA_PLAY_PAUSE) },
                contentDescription = "Play or pause media",
                shape = RoundedCornerShape(16.dp),
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(24.dp),
                )
            }

            TactileSurfaceButton(
                onClick = onOpenKeyboard,
                contentDescription = "Open keyboard text input",
                shape = RoundedCornerShape(16.dp),
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Keyboard,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = "Keys",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        maxLines = 1,
                    )
                }
            }
        }

        VerticalCapsuleRocker(
            topIcon = Icons.Rounded.KeyboardArrowUp,
            bottomIcon = Icons.Rounded.KeyboardArrowDown,
            topDescription = "Channel or page up",
            bottomDescription = "Channel or page down",
            label = "CH",
            readout = channelNumber.toString().padStart(2, '0'),
            highlightReadout = false,
            enabled = enabled,
            onTopTrigger = { onSendKey(RemoteKeyCode.CHANNEL_UP) },
            onBottomTrigger = { onSendKey(RemoteKeyCode.CHANNEL_DOWN) },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
    }
}

@Composable
private fun VerticalCapsuleRocker(
    topIcon: ImageVector,
    bottomIcon: ImageVector,
    topDescription: String,
    bottomDescription: String,
    label: String,
    readout: String,
    highlightReadout: Boolean,
    enabled: Boolean,
    onTopTrigger: () -> Unit,
    onBottomTrigger: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val capsuleShape = RoundedCornerShape(24.dp)
    Column(
        modifier = modifier
            .alpha(if (enabled) 1f else DisabledAlpha)
            .clip(capsuleShape)
            .background(SurfaceContainer, capsuleShape)
            .border(1.dp, HairlineBorder, capsuleShape),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HoldRepeatBox(
            onTrigger = onTopTrigger,
            contentDescription = topDescription,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) { pressed ->
            Icon(
                imageVector = topIcon,
                contentDescription = null,
                tint = if (pressed) ElectricCyan else TextPrimary,
                modifier = Modifier.size(24.dp),
            )
        }

        HorizontalDivider(thickness = 1.dp, color = HairlineBorder)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = readout,
                style = TabularIndicatorStyle,
                color = if (highlightReadout) ElectricCyan else TextSecondary,
                maxLines = 1,
            )
        }

        HorizontalDivider(thickness = 1.dp, color = HairlineBorder)

        HoldRepeatBox(
            onTrigger = onBottomTrigger,
            contentDescription = bottomDescription,
            shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) { pressed ->
            Icon(
                imageVector = bottomIcon,
                contentDescription = null,
                tint = if (pressed) ElectricCyan else TextPrimary,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

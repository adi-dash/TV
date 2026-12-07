package com.aditv.remote.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aditv.remote.data.model.AppShortcut
import com.aditv.remote.ui.theme.ElectricCyan
import com.aditv.remote.ui.theme.ElectricCyanSubtle
import com.aditv.remote.ui.theme.HairlineBorder
import com.aditv.remote.ui.theme.SurfaceContainer
import com.aditv.remote.ui.theme.SurfacePressed
import com.aditv.remote.ui.theme.TabularIndicatorStyle
import com.aditv.remote.ui.theme.TextPrimary
import com.aditv.remote.ui.theme.TextSecondary

/**
 * Compact 44.dp horizontal Quick App & Macro launcher strip sitting directly above the rocker deck.
 * App tiles disable cleanly (alpha = 0.38f) when disconnected; the trailing `Apps` and `Macros`
 * manager triggers remain interactive so shortcuts, presets, and wake macros are always accessible.
 */
@Composable
fun QuickAppLauncherStrip(
    shortcuts: List<AppShortcut>,
    activeAppLabel: String?,
    macroCount: Int,
    isMacroRunning: Boolean,
    enabled: Boolean,
    onLaunchApp: (AppShortcut) -> Unit,
    onOpenLauncherSheet: () -> Unit,
    onOpenMacroSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            contentPadding = PaddingValues(end = 2.dp),
        ) {
            items(shortcuts, key = { it.id }) { shortcut ->
                val isActive = enabled && activeAppLabel == shortcut.label
                TactileSurfaceButton(
                    onClick = { onLaunchApp(shortcut) },
                    contentDescription = "Launch ${shortcut.label} on TV",
                    shape = RoundedCornerShape(14.dp),
                    enabled = enabled,
                    minHeight = 44.dp,
                    containerColor = if (isActive) ElectricCyanSubtle else SurfaceContainer,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isActive) ElectricCyan.copy(alpha = 0.5f) else HairlineBorder,
                    ),
                    modifier = Modifier.height(44.dp),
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
                                .background(if (isActive) ElectricCyan else TextSecondary.copy(alpha = 0.5f)),
                        )
                        Text(
                            text = shortcut.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isActive) ElectricCyan else TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Trailing Apps manager trigger
        TactileSurfaceButton(
            onClick = onOpenLauncherSheet,
            contentDescription = "Manage quick app shortcuts (${shortcuts.size} saved)",
            shape = RoundedCornerShape(14.dp),
            enabled = true,
            minHeight = 44.dp,
            containerColor = SurfaceContainer,
            pressedColor = SurfacePressed,
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier.height(44.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Apps,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Apps",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    maxLines = 1,
                )
                CountBadge(count = shortcuts.size)
            }
        }

        // Trailing Macros trigger
        TactileSurfaceButton(
            onClick = onOpenMacroSheet,
            contentDescription = "Open remote macros ($macroCount saved)",
            shape = RoundedCornerShape(14.dp),
            enabled = true,
            minHeight = 44.dp,
            containerColor = if (isMacroRunning) ElectricCyanSubtle else SurfaceContainer,
            pressedColor = SurfacePressed,
            border = BorderStroke(
                width = 1.dp,
                color = if (isMacroRunning) ElectricCyan.copy(alpha = 0.5f) else HairlineBorder,
            ),
            modifier = Modifier.height(44.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Macros",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isMacroRunning) ElectricCyan else TextPrimary,
                    maxLines = 1,
                )
                CountBadge(count = macroCount)
            }
        }
    }
}

@Composable
private fun CountBadge(count: Int) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(SurfacePressed)
            .padding(horizontal = 4.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = count.toString(),
            style = TabularIndicatorStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
            color = ElectricCyan,
        )
    }
}

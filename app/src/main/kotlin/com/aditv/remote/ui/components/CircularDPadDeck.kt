package com.aditv.remote.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.aditv.remote.data.model.RemoteKeyCode
import com.aditv.remote.ui.theme.DisabledAlpha
import com.aditv.remote.ui.theme.ElectricCyan
import com.aditv.remote.ui.theme.HairlineBorder
import com.aditv.remote.ui.theme.SurfaceContainer
import com.aditv.remote.ui.theme.SurfacePressed
import com.aditv.remote.ui.theme.TextPrimary
import com.aditv.remote.ui.theme.TextSecondary
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class DPadSegment {
    UP,
    DOWN,
    LEFT,
    RIGHT,
    CENTER,
}

/**
 * Custom circular 5-way D-Pad surface with >= 48.dp cardinal touch arcs,
 * elevated center OK button, and lower utility row (Back, Home, Assistant).
 */
@Composable
fun CircularDPadDeck(
    enabled: Boolean,
    onSendKey: (RemoteKeyCode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val wheelDiameter = minOf(maxWidth, maxHeight).coerceIn(216.dp, 288.dp)
            val centerDiameter = (wheelDiameter * 0.36f).coerceAtLeast(80.dp)
            val cardinalOffset = wheelDiameter * 0.32f

            CircularDPadWheel(
                wheelDiameter = wheelDiameter,
                centerDiameter = centerDiameter,
                cardinalOffset = cardinalOffset,
                enabled = enabled,
                onSendKey = onSendKey,
            )
        }

        NavigationUtilityRow(
            enabled = enabled,
            onSendKey = onSendKey,
        )
    }
}

@Composable
private fun CircularDPadWheel(
    wheelDiameter: androidx.compose.ui.unit.Dp,
    centerDiameter: androidx.compose.ui.unit.Dp,
    cardinalOffset: androidx.compose.ui.unit.Dp,
    enabled: Boolean,
    onSendKey: (RemoteKeyCode) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var activeSegment by remember { mutableStateOf<DPadSegment?>(null) }

    val wheelScale by animateFloatAsState(
        targetValue = if (activeSegment != null && activeSegment != DPadSegment.CENTER && enabled) 0.96f else 1f,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "dpadWheelScale",
    )

    Box(
        modifier = Modifier
            .size(wheelDiameter)
            .alpha(if (enabled) 1f else DisabledAlpha)
            .graphicsLayer {
                scaleX = wheelScale
                scaleY = wheelScale
            },
        contentAlignment = Alignment.Center,
    ) {
        // Outer D-Pad ring with quadrant divider hairlines and active arc highlight
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(SurfaceContainer, CircleShape)
                .border(1.dp, HairlineBorder, CircleShape)
                .semantics { contentDescription = "Circular directional pad" }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(
                        onPress = { offset ->
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val dx = offset.x - center.x
                            val dy = offset.y - center.y
                            val dist = hypot(dx, dy)
                            val centerRadiusPx = centerDiameter.toPx() / 2f
                            val segment = if (dist <= centerRadiusPx) {
                                null
                            } else {
                                angleToCardinalSegment(dx, dy)
                            }
                            activeSegment = segment
                            if (segment != null) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            val released = tryAwaitRelease()
                            if (released && segment != null) {
                                val key = when (segment) {
                                    DPadSegment.UP -> RemoteKeyCode.DPAD_UP
                                    DPadSegment.DOWN -> RemoteKeyCode.DPAD_DOWN
                                    DPadSegment.LEFT -> RemoteKeyCode.DPAD_LEFT
                                    DPadSegment.RIGHT -> RemoteKeyCode.DPAD_RIGHT
                                    DPadSegment.CENTER -> RemoteKeyCode.DPAD_CENTER
                                }
                                onSendKey(key)
                            }
                            activeSegment = null
                        },
                    )
                },
        ) {
            val radius = size.minDimension / 2f
            val centerRadius = centerDiameter.toPx() / 2f
            val activeStartAngle = when (activeSegment) {
                DPadSegment.RIGHT -> -45f
                DPadSegment.DOWN -> 45f
                DPadSegment.LEFT -> 135f
                DPadSegment.UP -> -135f
                DPadSegment.CENTER, null -> null
            }

            if (activeStartAngle != null) {
                drawArc(
                    color = SurfacePressed,
                    startAngle = activeStartAngle,
                    sweepAngle = 90f,
                    useCenter = true,
                )
            }

            // Diagonal hairline dividers between the 4 cardinal arcs
            val diag = 0.70710677f
            val innerStart = centerRadius + 4.dp.toPx()
            val outerEnd = radius - 6.dp.toPx()
            listOf(
                Offset(diag, diag),
                Offset(-diag, diag),
                Offset(-diag, -diag),
                Offset(diag, -diag),
            ).forEach { dir ->
                drawLine(
                    color = Color.White.copy(alpha = 0.06f),
                    start = Offset(center.x + dir.x * innerStart, center.y + dir.y * innerStart),
                    end = Offset(center.x + dir.x * outerEnd, center.y + dir.y * outerEnd),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            drawCircle(
                color = HairlineBorder,
                radius = radius - 0.5.dp.toPx(),
                style = Stroke(width = 1.dp.toPx()),
            )
        }

        // Cardinal directional icons (anchored with >= 48.dp hit areas)
        CardinalChevron(
            icon = Icons.Rounded.KeyboardArrowUp,
            description = "Navigate up",
            isActive = activeSegment == DPadSegment.UP,
            modifier = Modifier.offset { IntOffset(0, -cardinalOffset.roundToPx()) },
        )
        CardinalChevron(
            icon = Icons.Rounded.KeyboardArrowDown,
            description = "Navigate down",
            isActive = activeSegment == DPadSegment.DOWN,
            modifier = Modifier.offset { IntOffset(0, cardinalOffset.roundToPx()) },
        )
        CardinalChevron(
            icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
            description = "Navigate left",
            isActive = activeSegment == DPadSegment.LEFT,
            modifier = Modifier.offset { IntOffset(-cardinalOffset.roundToPx(), 0) },
        )
        CardinalChevron(
            icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            description = "Navigate right",
            isActive = activeSegment == DPadSegment.RIGHT,
            modifier = Modifier.offset { IntOffset(cardinalOffset.roundToPx(), 0) },
        )

        // Elevated circular center OK button
        TactileSurfaceButton(
            onClick = { onSendKey(RemoteKeyCode.DPAD_CENTER) },
            contentDescription = "Select OK",
            shape = CircleShape,
            enabled = enabled,
            containerColor = SurfacePressed,
            pressedColor = ElectricCyan.copy(alpha = 0.22f),
            border = BorderStroke(
                width = 1.dp,
                color = if (enabled) ElectricCyan.copy(alpha = 0.35f) else HairlineBorder,
            ),
            modifier = Modifier.size(centerDiameter),
        ) { pressed ->
            Text(
                text = "OK",
                style = MaterialTheme.typography.titleMedium,
                color = if (pressed) ElectricCyan else TextPrimary,
            )
        }
    }
}

@Composable
private fun CardinalChevron(
    icon: ImageVector,
    description: String,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.size(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (isActive) ElectricCyan else TextPrimary,
            modifier = Modifier.size(28.dp),
        )
    }
}

private fun angleToCardinalSegment(dx: Float, dy: Float): DPadSegment {
    val angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble()))
    return when {
        angle >= -45.0 && angle < 45.0 -> DPadSegment.RIGHT
        angle >= 45.0 && angle < 135.0 -> DPadSegment.DOWN
        angle >= -135.0 && angle < -45.0 -> DPadSegment.UP
        else -> DPadSegment.LEFT
    }
}

/**
 * Shared Back / Home / Google Assistant utility bar anchored below both D-Pad and Trackpad decks.
 */
@Composable
fun NavigationUtilityRow(
    enabled: Boolean,
    onSendKey: (RemoteKeyCode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UtilityActionPill(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            label = "Back",
            contentDescription = "Back",
            enabled = enabled,
            onClick = { onSendKey(RemoteKeyCode.BACK) },
            modifier = Modifier.weight(1f),
        )
        UtilityActionPill(
            icon = Icons.Rounded.Home,
            label = "Home",
            contentDescription = "Home",
            enabled = enabled,
            onClick = { onSendKey(RemoteKeyCode.HOME) },
            modifier = Modifier.weight(1f),
        )
        UtilityActionPill(
            icon = Icons.Rounded.Mic,
            label = "Voice",
            contentDescription = "Voice Assistant (tap) or TV Search (long-press)",
            enabled = enabled,
            accentTint = ElectricCyan,
            onClick = { onSendKey(RemoteKeyCode.VOICE_ASSIST) },
            onLongClick = { onSendKey(RemoteKeyCode.SEARCH) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun UtilityActionPill(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    accentTint: Color = TextPrimary,
) {
    TactileSurfaceButton(
        onClick = onClick,
        onLongClick = onLongClick,
        contentDescription = contentDescription,
        shape = RoundedCornerShape(16.dp),
        enabled = enabled,
        modifier = modifier.height(52.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentTint,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                maxLines = 1,
            )
        }
    }
}

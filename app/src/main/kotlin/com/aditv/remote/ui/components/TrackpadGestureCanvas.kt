package com.aditv.remote.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.aditv.remote.data.model.RemoteKeyCode
import com.aditv.remote.ui.theme.DisabledAlpha
import com.aditv.remote.ui.theme.ElectricCyan
import com.aditv.remote.ui.theme.HairlineBorder
import com.aditv.remote.ui.theme.SurfaceContainer
import com.aditv.remote.ui.theme.SurfacePressed
import com.aditv.remote.ui.theme.TextMuted
import kotlin.math.abs

/**
 * Full-bleed Trackpad gesture canvas with a 24.dp dot-matrix grid.
 * - Tap -> DPAD_CENTER
 * - Directional swipe -> DPAD_UP / DPAD_DOWN / DPAD_LEFT / DPAD_RIGHT
 * - Right-edge drag OR two-finger vertical drag -> continuous scroll (DPAD_UP / DPAD_DOWN)
 */
@Composable
fun TrackpadGestureCanvas(
    enabled: Boolean,
    onSendKey: (RemoteKeyCode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val swipeStepPx = with(density) { 42.dp.toPx() }
    val scrollStepPx = with(density) { 28.dp.toPx() }
    val edgeStripWidthPx = with(density) { 48.dp.toPx() }

    var isTouched by remember { mutableStateOf(false) }
    var lastTouchPoint by remember { mutableStateOf<Offset?>(null) }
    var activeGestureLabel by remember { mutableStateOf("Tap = OK  •  Swipe = Move  •  2-Finger / Edge = Scroll") }
    val scale = rememberTactileScale(isTouched && enabled)

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .alpha(if (enabled) 1f else DisabledAlpha)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(RoundedCornerShape(24.dp))
                .background(if (isTouched && enabled) SurfacePressed else SurfaceContainer)
                .border(1.dp, HairlineBorder, RoundedCornerShape(24.dp))
                .semantics {
                    contentDescription = "Trackpad gesture area. Tap for OK, swipe to navigate, two-finger or right edge drag to scroll."
                }
                // Two-finger vertical scroll gesture listener
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var accumY = 0f
                        var prevAvgY: Float? = null
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                val avgY = pressed.map { it.position.y }.average().toFloat()
                                val lastY = prevAvgY
                                if (lastY != null) {
                                    accumY += (avgY - lastY)
                                    while (abs(accumY) >= scrollStepPx) {
                                        val key = if (accumY > 0f) RemoteKeyCode.DPAD_DOWN else RemoteKeyCode.DPAD_UP
                                        accumY += if (accumY > 0f) -scrollStepPx else scrollStepPx
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        activeGestureLabel = if (key == RemoteKeyCode.DPAD_DOWN) "Scroll Down" else "Scroll Up"
                                        onSendKey(key)
                                    }
                                }
                                prevAvgY = avgY
                                pressed.forEach { it.consume() }
                            } else {
                                prevAvgY = null
                                accumY = 0f
                            }
                        }
                    }
                }
                // Tap -> DPAD_CENTER
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(
                        onPress = { offset ->
                            isTouched = true
                            lastTouchPoint = offset
                            tryAwaitRelease()
                            isTouched = false
                            lastTouchPoint = null
                        },
                        onTap = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            activeGestureLabel = "OK"
                            onSendKey(RemoteKeyCode.DPAD_CENTER)
                        },
                    )
                }
                // Single-finger directional swipe + right-edge scroll
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    var accumX = 0f
                    var accumY = 0f
                    var isEdgeScroll = false

                    detectDragGestures(
                        onDragStart = { startOffset ->
                            isTouched = true
                            lastTouchPoint = startOffset
                            accumX = 0f
                            accumY = 0f
                            isEdgeScroll = startOffset.x >= (size.width - edgeStripWidthPx)
                        },
                        onDragEnd = {
                            isTouched = false
                            lastTouchPoint = null
                        },
                        onDragCancel = {
                            isTouched = false
                            lastTouchPoint = null
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            lastTouchPoint = change.position
                            if (isEdgeScroll) {
                                accumY += dragAmount.y
                                while (abs(accumY) >= scrollStepPx) {
                                    val key = if (accumY > 0f) RemoteKeyCode.DPAD_DOWN else RemoteKeyCode.DPAD_UP
                                    accumY += if (accumY > 0f) -scrollStepPx else scrollStepPx
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    activeGestureLabel = if (key == RemoteKeyCode.DPAD_DOWN) "Edge Scroll Down" else "Edge Scroll Up"
                                    onSendKey(key)
                                }
                            } else {
                                accumX += dragAmount.x
                                accumY += dragAmount.y
                                if (abs(accumX) >= swipeStepPx || abs(accumY) >= swipeStepPx) {
                                    val key = if (abs(accumX) > abs(accumY)) {
                                        if (accumX > 0f) RemoteKeyCode.DPAD_RIGHT else RemoteKeyCode.DPAD_LEFT
                                    } else {
                                        if (accumY > 0f) RemoteKeyCode.DPAD_DOWN else RemoteKeyCode.DPAD_UP
                                    }
                                    accumX = 0f
                                    accumY = 0f
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    activeGestureLabel = key.label
                                    onSendKey(key)
                                }
                            }
                        },
                    )
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val spacingPx = 24.dp.toPx()
                val dotRadius = 1.25.dp.toPx()
                val dotColor = Color.White.copy(alpha = 0.10f)
                val edgeGuideX = size.width - 48.dp.toPx()

                var x = spacingPx / 2f
                while (x < size.width) {
                    var y = spacingPx / 2f
                    while (y < size.height) {
                        val isEdgeZone = x >= edgeGuideX
                        drawCircle(
                            color = if (isEdgeZone) ElectricCyan.copy(alpha = 0.18f) else dotColor,
                            radius = dotRadius,
                            center = Offset(x, y),
                        )
                        y += spacingPx
                    }
                    x += spacingPx
                }

                // Subtle vertical scroll-strip divider near the right edge
                drawLine(
                    color = Color.White.copy(alpha = 0.06f),
                    start = Offset(edgeGuideX, 16.dp.toPx()),
                    end = Offset(edgeGuideX, size.height - 16.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                )

                lastTouchPoint?.let { touch ->
                    drawCircle(
                        color = ElectricCyan.copy(alpha = 0.24f),
                        radius = 22.dp.toPx(),
                        center = touch,
                    )
                }
            }

            Text(
                text = activeGestureLabel,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }

        NavigationUtilityRow(
            enabled = enabled,
            onSendKey = onSendKey,
        )
    }
}

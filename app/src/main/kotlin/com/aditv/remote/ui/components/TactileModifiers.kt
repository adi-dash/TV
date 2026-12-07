package com.aditv.remote.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aditv.remote.ui.theme.DisabledAlpha
import com.aditv.remote.ui.theme.HairlineBorder
import com.aditv.remote.ui.theme.SurfaceContainer
import com.aditv.remote.ui.theme.SurfacePressed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Animates a tactile 0.96f press scale over 120ms using FastOutSlowInEasing.
 */
@Composable
fun rememberTactileScale(isPressed: Boolean): Float {
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "tactileScale",
    )
    return scale
}

/**
 * Tactile surface button with OLED surface states, 1.dp hairline border,
 * TextHandleMove haptic feedback, and 0.96f/120ms press scale.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TactileSurfaceButton(
    onClick: () -> Unit,
    contentDescription: String,
    shape: Shape,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minHeight: Dp = 48.dp,
    onLongClick: (() -> Unit)? = null,
    containerColor: Color = SurfaceContainer,
    pressedColor: Color = SurfacePressed,
    border: BorderStroke = BorderStroke(1.dp, HairlineBorder),
    content: @Composable BoxScope.(isPressed: Boolean) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale = rememberTactileScale(isPressed && enabled)

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = minHeight)
            .alpha(if (enabled) 1f else DisabledAlpha)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (isPressed && enabled) pressedColor else containerColor, shape)
            .border(border, shape)
            .semantics { this.contentDescription = contentDescription }
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        enabled = enabled,
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClick()
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongClick()
                        },
                    )
                } else {
                    Modifier.clickable(
                        enabled = enabled,
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClick()
                        },
                    )
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        content(isPressed && enabled)
    }
}

/**
 * Press-and-hold repeating tactile control used for Volume and Channel rockers.
 */
@Composable
fun HoldRepeatBox(
    onTrigger: () -> Unit,
    contentDescription: String,
    shape: Shape,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    initialDelayMs: Long = 350L,
    repeatIntervalMs: Long = 120L,
    pressedColor: Color = SurfacePressed,
    content: @Composable BoxScope.(isPressed: Boolean) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnTrigger by rememberUpdatedState(onTrigger)
    val coroutineScope = rememberCoroutineScope()
    var isPressed by remember { mutableStateOf(false) }
    val scale = rememberTactileScale(isPressed && enabled)

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (isPressed && enabled) pressedColor else Color.Transparent, shape)
            .semantics { this.contentDescription = contentDescription }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    isPressed = true
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnTrigger()
                    val repeatJob = coroutineScope.launch {
                        delay(initialDelayMs)
                        while (currentEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnTrigger()
                            delay(repeatIntervalMs)
                        }
                    }
                    waitForUpOrCancellation()
                    repeatJob.cancel()
                    isPressed = false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        content(isPressed && enabled)
    }
}

package com.example.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.launch

@Stable
class RoomeeHaptics(
    private val haptic: HapticFeedback,
    private val view: View
) {
    fun tap() {
        runCatching {
            val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                HapticFeedbackConstants.KEYBOARD_TAP
            } else {
                HapticFeedbackConstants.VIRTUAL_KEY
            }
            if (!view.performHapticFeedback(constant)) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }.onFailure {
            runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        }
    }

    fun tick() {
        runCatching {
            if (!view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }.onFailure {
            runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        }
    }

    fun confirm() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (!view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            } else {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }.onFailure {
            runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        }
    }

    fun thump() {
        runCatching {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
}

@Composable
fun rememberRoomeeHaptics(): RoomeeHaptics {
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    return remember(haptic, view) { RoomeeHaptics(haptic, view) }
}

/**
 * Adds subtle spring scale compression when an interactive icon or pill is pressed.
 */
fun Modifier.iconPressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.86f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "icon_press_scale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Wraps an icon slot with a springy pop + micro-tilt impulse whenever triggered.
 */
@Composable
fun AnimatedActionIcon(
    triggerKey: Any?,
    modifier: Modifier = Modifier,
    tiltDegrees: Float = 12f,
    content: @Composable () -> Unit
) {
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    val rotation = remember { Animatable(0f) }

    androidx.compose.runtime.LaunchedEffect(triggerKey) {
        if (triggerKey != null && triggerKey != 0 && triggerKey != false) {
            scope.launch {
                scale.snapTo(0.84f)
                scale.animateTo(
                    targetValue = 1.18f,
                    animationSpec = tween(durationMillis = 110)
                )
                scale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
            if (tiltDegrees != 0f) {
                scope.launch {
                    rotation.animateTo(-tiltDegrees, tween(70))
                    rotation.animateTo(tiltDegrees * 0.6f, tween(80))
                    rotation.animateTo(
                        0f,
                        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                    )
                }
            }
        }
    }

    Box(
        modifier = modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
            rotationZ = rotation.value
        }
    ) {
        content()
    }
}

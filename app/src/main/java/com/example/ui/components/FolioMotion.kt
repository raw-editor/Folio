package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Shared iOS-inspired spring specifications scaled smoothly by the user's Animation Speed setting.
 * All visual transforms run on the GPU via graphicsLayer for locked 60fps on low-end Android 9+ devices.
 */
object FolioSprings {
    fun <T> iosFluid(animSpeed: Float = 1f) = spring<T>(
        stiffness = (340f * animSpeed.coerceIn(0.5f, 2f)),
        dampingRatio = 0.80f
    )

    fun <T> iosSnappy(animSpeed: Float = 1f) = spring<T>(
        stiffness = (460f * animSpeed.coerceIn(0.5f, 2f)),
        dampingRatio = 0.76f
    )

    fun <T> iosBouncy(animSpeed: Float = 1f) = spring<T>(
        stiffness = (380f * animSpeed.coerceIn(0.5f, 2f)),
        dampingRatio = 0.68f
    )

    fun <T> iosHeroMorph(animSpeed: Float = 1f) = spring<T>(
        stiffness = (320f * animSpeed.coerceIn(0.5f, 2f)),
        dampingRatio = 0.82f
    )
}

/**
 * Adds tactile iOS spring press-down squish without triggering parent recompositions.
 */
fun Modifier.iosSpringPress(
    pressedScale: Float = 0.94f,
    enabled: Boolean = true
): Modifier = composed {
    if (!enabled) return@composed this
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            stiffness = Spring.StiffnessMediumLow,
            dampingRatio = 0.65f
        ),
        label = "ios_press_scale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(enabled) {
            awaitPointerEventScope {
                while (true) {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    waitForUpOrCancellation()
                    pressed = false
                }
            }
        }
}

package com.hyper.enhanced.ui.motion

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

object HyperMotion {
    /** Smooth interruptible spring for spatial movement and layout transitions. */
    val SpatialSpring = spring<IntOffset>(
        dampingRatio = 0.84f,
        stiffness = 380f
    )

    /** Smooth interruptible spring for vertical expand/shrink transitions. */
    val SizeSpring = spring<IntSize>(
        dampingRatio = 0.84f,
        stiffness = 380f
    )

    /** Snappy damped spring for press feedback and icon scale transitions. */
    val SnappySpring = spring<Float>(
        dampingRatio = 0.72f,
        stiffness = 520f
    )

    /** Gentle spring for opacity, color, and subtle micro-interactions. */
    val EffectSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 400f
    )
}

class HyperHaptics(private val view: View) {

    fun tap() {
        perform(HapticFeedbackConstants.CONTEXT_CLICK)
    }

    fun tick() {
        perform(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun confirm() {
        perform(HapticFeedbackConstants.CONFIRM)
    }

    fun reject() {
        perform(HapticFeedbackConstants.REJECT)
    }

    fun toggle(checked: Boolean) {
        perform(
            if (checked) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF
        )
    }

    private fun perform(constant: Int) {
        runCatching {
            view.performHapticFeedback(constant)
        }
    }
}

@Composable
fun rememberHyperHaptics(): HyperHaptics {
    val view = LocalView.current
    return remember(view) { HyperHaptics(view) }
}

/**
 * Clickable modifier with interruptible spring press-scale feedback and optional semantic haptics.
 */
fun Modifier.springPressClickable(
    enabled: Boolean = true,
    scaleDown: Float = 0.96f,
    onHaptic: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) scaleDown else 1f,
        animationSpec = HyperMotion.SnappySpring,
        label = "springPressScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = {
                onHaptic?.invoke()
                onClick()
            }
        )
}

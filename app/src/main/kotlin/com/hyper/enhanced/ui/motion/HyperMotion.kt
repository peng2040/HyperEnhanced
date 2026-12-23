package com.hyper.enhanced.ui.motion

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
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
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI

object HyperMotion {

    /** Converts MIUIX/Folme (damping, response) parameters to a Compose SpringSpec. */
    fun <T> folmeSpringSpec(
        damping: Float,
        response: Float,
        visibilityThreshold: T? = null
    ): SpringSpec<T> {
        val omega = (2.0 * PI / response.coerceAtLeast(0.05f)).toFloat()
        return spring(
            dampingRatio = damping,
            stiffness = omega * omega,
            visibilityThreshold = visibilityThreshold
        )
    }

    /** Smooth interruptible spring for spatial movement and page transitions. */
    val SpatialSpring = folmeSpringSpec<IntOffset>(
        damping = 0.92f,
        response = 0.34f
    )

    /** Smooth interruptible spring for vertical expand/shrink transitions. */
    val SizeSpring = folmeSpringSpec<IntSize>(
        damping = 0.92f,
        response = 0.34f
    )

    /** Non-bouncy HyperOS press-down / press-up springs matching MIUIX GlassMotion. */
    val PressDown = folmeSpringSpec<Float>(damping = 0.99f, response = 0.15f)
    val PressUp = folmeSpringSpec<Float>(damping = 0.99f, response = 0.30f)

    /** Leading and trailing springs for the continuous floating nav capsule indicator. */
    val NavIndicatorLead = folmeSpringSpec<Float>(damping = 0.72f, response = 0.38f)
    val NavIndicatorTrail = folmeSpringSpec<Float>(damping = 0.78f, response = 0.48f)
    val NavDragFollow = folmeSpringSpec<Float>(damping = 1.0f, response = 0.14f)

    /** Snappy spring for subtle badge pop and status transitions. */
    val SnappySpring = folmeSpringSpec<Float>(damping = 0.85f, response = 0.28f)

    /** Gentle spring for opacity and micro-interactions. */
    val EffectSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 400f
    )
}

/**
 * Restrained haptic wrapper aligned with Compose/MIUIX LocalHapticFeedback.
 * Note: MIUIX SwitchPreference / Switch already performs native ToggleOn/ToggleOff haptics;
 * callers must NOT trigger additional haptics inside SwitchPreference callbacks.
 */
class HyperHaptics(private val haptic: HapticFeedback) {

    /** Subtle mechanical tick for dragging across nav tabs or stepping numeric values. */
    fun tick() {
        runCatching {
            haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
    }

    /** Crisp light click for intentional action triggers. */
    fun tap() {
        runCatching {
            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
        }
    }

    /** Semantic confirm for primary commit actions (import / sync / confirmed restart). */
    fun confirm() {
        runCatching {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        }
    }

    /** Semantic reject for destructive clear / disable-all actions. */
    fun reject() {
        runCatching {
            haptic.performHapticFeedback(HapticFeedbackType.Reject)
        }
    }
}

@Composable
fun rememberHyperHaptics(): HyperHaptics {
    val haptic = LocalHapticFeedback.current
    return remember(haptic) { HyperHaptics(haptic) }
}

/**
 * Clickable modifier with natural non-bouncy HyperOS press-scale feedback.
 */
fun Modifier.springPressClickable(
    enabled: Boolean = true,
    scaleDown: Float = 0.975f,
    onHaptic: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) scaleDown else 1f,
        animationSpec = if (isPressed) HyperMotion.PressDown else HyperMotion.PressUp,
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

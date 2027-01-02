package com.hyper.enhanced.design.motion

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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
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

    /** Non-bouncy HyperOS press-down / press-up springs matching MIUIX GlassMotion. */
    val PressDown = folmeSpringSpec<Float>(damping = 0.99f, response = 0.15f)
    val PressUp = folmeSpringSpec<Float>(damping = 0.99f, response = 0.30f)

    /** Snappy spring for subtle badge pop and status transitions. */
    val SnappySpring = folmeSpringSpec<Float>(damping = 0.85f, response = 0.28f)

    /** Gentle spring for opacity and micro-interactions. */
    val EffectSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 400f
    )
}

/**
 * Process-wide monotonic debounce guard preventing stacked double-haptics
 * when parent callbacks and child controls both fire within a single gesture.
 */
object HyperHapticsGuard {
    const val DEFAULT_WINDOW_MS: Long = 50L

    private val lock = Any()
    private var lastTriggerMs: Long = Long.MIN_VALUE

    @Volatile
    internal var clockMs: () -> Long = { System.nanoTime() / 1_000_000L }

    internal fun reset() {
        synchronized(lock) {
            lastTriggerMs = Long.MIN_VALUE
        }
    }

    fun tryAcquire(windowMs: Long = DEFAULT_WINDOW_MS): Boolean {
        val now = clockMs()
        synchronized(lock) {
            if (lastTriggerMs != Long.MIN_VALUE && (now - lastTriggerMs) < windowMs) {
                return false
            }
            lastTriggerMs = now
            return true
        }
    }
}

/**
 * Restrained haptic wrapper aligned with Compose/MIUIX LocalHapticFeedback.
 * All calls pass through [HyperHapticsGuard] to prevent double vibration within 50ms.
 */
class HyperHaptics(private val haptic: HapticFeedback) {

    private fun perform(type: HapticFeedbackType) {
        if (!HyperHapticsGuard.tryAcquire()) return
        try {
            haptic.performHapticFeedback(type)
        } catch (_: Throwable) {
            // Ignore platform haptic failures on devices without vibrator support.
        }
    }

    /** Subtle mechanical tick for dragging across nav tabs or stepping numeric values. */
    fun tick() = perform(HapticFeedbackType.SegmentFrequentTick)

    /** Crisp light click for intentional action triggers. */
    fun tap() = perform(HapticFeedbackType.ContextClick)

    /** Semantic confirm for primary commit actions (import / sync / confirmed restart). */
    fun confirm() = perform(HapticFeedbackType.Confirm)

    /** Semantic reject for destructive clear / disable-all actions. */
    fun reject() = perform(HapticFeedbackType.Reject)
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
    onClickLabel: String? = null,
    role: Role? = null,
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
            onClickLabel = onClickLabel,
            role = role,
            onClick = {
                onHaptic?.invoke()
                onClick()
            }
        )
}

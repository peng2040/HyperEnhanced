package com.hyper.enhanced.design

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.design.motion.HyperMotion
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.design.motion.springPressClickable
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

@Immutable
data class FeedbackBannerMessage(
    val text: String,
    val isError: Boolean = false,
    val id: Long = System.nanoTime()
)

/**
 * Computes baseline auto-dismiss timeout for feedback banners (M3 Snackbar duration guidance).
 */
fun resolveFeedbackTimeoutMillis(message: String, isError: Boolean): Long {
    return if (isError || message.length >= 20) 5000L else 3500L
}

@Composable
fun HyperFeedbackPillOverlay(
    feedbackBanner: FeedbackBannerMessage?,
    onDismiss: () -> Unit,
    bottomOffset: Dp,
    modifier: Modifier = Modifier
) {
    val haptics = rememberHyperHaptics()
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 28.dp.toPx() }
    var lastMsg by remember { mutableStateOf(feedbackBanner) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(feedbackBanner?.id) {
        if (feedbackBanner != null) {
            lastMsg = feedbackBanner
            dragOffsetY = 0f
        }
    }

    val animatedBottom by animateDpAsState(
        targetValue = bottomOffset,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 460f),
        label = "feedbackPillBottomOffset"
    )
    val animatedDragOffsetY by animateFloatAsState(
        targetValue = dragOffsetY,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 520f),
        label = "feedbackPillDragOffsetY"
    )
    val pillShape = remember { RoundedCornerShape(24.dp) }

    AnimatedVisibility(
        visible = feedbackBanner != null,
        enter = slideInVertically(HyperMotion.SpatialSpring) { it } + fadeIn(tween(180)),
        exit = slideOutVertically(HyperMotion.SpatialSpring) { it } + fadeOut(tween(150)),
        modifier = modifier
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = animatedBottom)
    ) {
        val msg = feedbackBanner ?: lastMsg
        if (msg != null) {
            val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
            val containerColor = when {
                msg.isError && isDark -> Color(0xE63D1F21)
                msg.isError -> Color(0xF2FDECEE)
                isDark -> Color(0xE6222326)
                else -> Color(0xF5FFFFFF)
            }
            val borderColor = when {
                msg.isError && isDark -> Color(0x40FF7B82)
                msg.isError -> Color(0x28D93025)
                isDark -> Color.White.copy(alpha = 0.14f)
                else -> Color.Black.copy(alpha = 0.08f)
            }
            val contentColor = when {
                msg.isError && isDark -> Color(0xFFFFB4B8)
                msg.isError -> Color(0xFFB3261E)
                isDark -> Color(0xFFF2F3F5)
                else -> Color(0xFF1C1C1E)
            }
            val iconTint = when {
                msg.isError -> contentColor
                else -> MiuixTheme.colorScheme.primary
            }
            Row(
                modifier = Modifier
                    .offset { IntOffset(0, animatedDragOffsetY.roundToInt().coerceAtLeast(0)) }
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { delta ->
                            dragOffsetY = (dragOffsetY + delta).coerceAtLeast(0f)
                        },
                        onDragStopped = { velocity ->
                            if (dragOffsetY >= dismissThresholdPx || velocity > 600f) {
                                haptics.tap()
                                onDismiss()
                            } else {
                                dragOffsetY = 0f
                            }
                        }
                    )
                    .shadow(
                        elevation = if (isDark) 6.dp else 8.dp,
                        shape = pillShape,
                        ambientColor = Color.Black.copy(alpha = 0.14f),
                        spotColor = Color.Black.copy(alpha = 0.18f)
                    )
                    .heightIn(min = 48.dp)
                    .clip(pillShape)
                    .background(containerColor)
                    .border(0.75.dp, borderColor, pillShape)
                    .springPressClickable(
                        scaleDown = 0.96f,
                        onHaptic = { haptics.tap() },
                        onClick = onDismiss
                    )
                    .semantics {
                        role = Role.Button
                        liveRegion = if (msg.isError) LiveRegionMode.Assertive else LiveRegionMode.Polite
                        onClick(label = "关闭提示", action = null)
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedContent(
                    targetState = msg,
                    contentKey = { it.id },
                    transitionSpec = {
                        fadeIn(tween(140)) togetherWith fadeOut(tween(100))
                    },
                    label = "feedbackPillContent"
                ) { current ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Symbol(
                            symbol = if (current.isError) MiuixIcons.Symbol.Info else MiuixIcons.Symbol.Ok,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = current.text,
                            style = MiuixTheme.textStyles.footnote1,
                            fontWeight = FontWeight.Medium,
                            color = contentColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

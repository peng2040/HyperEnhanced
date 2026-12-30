package com.hyper.enhanced.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.design.motion.HyperMotion
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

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
    val animatedBottom by animateDpAsState(
        targetValue = bottomOffset,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 460f),
        label = "feedbackPillBottomOffset"
    )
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
        val msg = feedbackBanner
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
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(containerColor)
                    .border(0.75.dp, borderColor, RoundedCornerShape(24.dp))
                    .clickable(onClickLabel = "关闭提示", onClick = onDismiss)
                    .semantics {
                        liveRegion = if (msg.isError) LiveRegionMode.Assertive else LiveRegionMode.Polite
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Symbol(
                    symbol = if (msg.isError) MiuixIcons.Symbol.Info else MiuixIcons.Symbol.Ok,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = msg.text,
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

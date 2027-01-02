package com.hyper.enhanced.design

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.hyper.enhanced.design.motion.HyperMotion
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

@Composable
fun NativePickerSheetFrame(
    title: String,
    subtitle: String? = null,
    dismissible: Boolean = true,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val haptics = rememberHyperHaptics()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var shown by remember { mutableStateOf(false) }
    var isDismissing by remember { mutableStateOf(false) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val dismissThresholdPx = with(density) { 110.dp.toPx() }

    LaunchedEffect(Unit) { shown = true }

    fun requestDismiss() {
        if (!dismissible || isDismissing) return
        isDismissing = true
        shown = false
        scope.launch {
            delay(170L)
            onDismiss()
        }
    }

    val animatedDragOffsetY by animateFloatAsState(
        targetValue = dragOffsetY,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 520f),
        label = "sheetDragOffsetY"
    )
    val scrimAlpha by animateFloatAsState(
        targetValue = if (shown) {
            (1f - (dragOffsetY / (dismissThresholdPx * 2.4f)).coerceIn(0f, 0.7f))
        } else 0f,
        animationSpec = tween(180),
        label = "sheetScrimAlpha"
    )

    BackHandler(enabled = dismissible, onBack = ::requestDismiss)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f * scrimAlpha))
            .then(
                if (dismissible) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = "关闭面板",
                        onClick = ::requestDismiss
                    )
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
        val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        val sheetSurface = if (isDark) MiuixTheme.colorScheme.surfaceContainer else MiuixTheme.colorScheme.background
        val sheetBorder = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f)
        val maxContentHeight = min(560.dp, maxHeight * 0.78f)
        AnimatedVisibility(
            visible = shown,
            enter = slideInVertically(HyperMotion.SpatialSpring) { it } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(160)) { it } + fadeOut(tween(140))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .offset { IntOffset(0, animatedDragOffsetY.roundToInt().coerceAtLeast(0)) }
                    .pointerInput(Unit) { detectTapGestures {} }
                    .shadow(
                        elevation = 16.dp,
                        shape = sheetShape,
                        ambientColor = Color.Black.copy(alpha = if (isDark) 0.55f else 0.16f),
                        spotColor = Color.Black.copy(alpha = if (isDark) 0.65f else 0.22f)
                    )
                    .clip(sheetShape)
                    .background(sheetSurface, sheetShape)
                    .border(width = 0.75.dp, color = sheetBorder, shape = sheetShape)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Drag handle & header area support pull-to-dismiss without fighting inner scroll
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .draggable(
                            enabled = dismissible,
                            orientation = Orientation.Vertical,
                            state = rememberDraggableState { delta ->
                                dragOffsetY = (dragOffsetY + delta).coerceAtLeast(0f)
                            },
                            onDragStopped = { velocity ->
                                if (dragOffsetY >= dismissThresholdPx || velocity > 900f) {
                                    haptics.tap()
                                    requestDismiss()
                                } else {
                                    dragOffsetY = 0f
                                }
                            }
                        ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(38.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.28f))
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = title,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxContentHeight)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content
                )
            }
        }
    }
}

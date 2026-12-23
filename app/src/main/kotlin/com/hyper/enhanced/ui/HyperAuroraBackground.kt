package com.hyper.enhanced.ui

import android.graphics.Paint as AndroidPaint
import android.graphics.RuntimeShader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas

/**
 * Dynamic GPU-rendered aurora gradient inspired by HyperOS 4 "My Device" & SuperLyric header.
 *
 * Uses an Android native [AndroidPaint] with explicit shader re-assignment inside [drawIntoCanvas]
 * so HWUI always captures updated AGSL RuntimeShader uniforms on Android 14–17.
 * Frame updates are read strictly inside the draw scope (zero recomposition per frame), capped at ~60fps,
 * and paused automatically whenever [animate] is false (tab inactive or pager dragging).
 */
@Composable
fun HyperAuroraBackground(
    baseBackground: Color,
    animate: Boolean,
    modifier: Modifier = Modifier
) {
    val isDark = baseBackground.luminance() < 0.5f
    val timeState = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        var lastFrameNanos = -1L
        var lastEmitNanos = -1L
        var accSec = timeState.floatValue
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos < 0L) {
                    lastFrameNanos = frameNanos
                    lastEmitNanos = frameNanos
                    return@withFrameNanos
                }
                val dtNanos = frameNanos - lastFrameNanos
                lastFrameNanos = frameNanos
                // Clamp delta so resuming after pause never jumps abruptly
                val clampedDt = (dtNanos / 1_000_000_000f).coerceIn(0f, 0.1f)
                accSec += clampedDt
                // Throttle GPU fragment evaluation to ~60fps on 120/144Hz panels
                if (frameNanos - lastEmitNanos >= 15_500_000L) {
                    lastEmitNanos = frameNanos
                    timeState.floatValue = accSec
                }
            }
        }
    }

    val shader = remember {
        runCatching { RuntimeShader(AURORA_AGSL) }.getOrNull()
    }
    val nativePaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width.coerceAtLeast(1f)
        val h = size.height.coerceAtLeast(1f)
        val currentTime = timeState.floatValue

        if (shader != null) {
            shader.setFloatUniform("uResolution", w, h)
            shader.setFloatUniform("uTime", currentTime)
            shader.setFloatUniform("uIsDark", if (isDark) 1f else 0f)
            shader.setFloatUniform(
                "uBaseColor",
                baseBackground.red,
                baseBackground.green,
                baseBackground.blue
            )
            // Force HWUI to snapshot the updated uniform buffer every frame
            drawIntoCanvas { canvas ->
                nativePaint.shader = null
                nativePaint.shader = shader
                canvas.nativeCanvas.drawRect(0f, 0f, w, h, nativePaint)
            }
        } else {
            val topTint = if (isDark) Color(0xFF141840) else Color(0xFFDCE6FF)
            val leftOrb = if (isDark) Color(0xFF1E3C96).copy(alpha = 0.65f) else Color(0xFF8AB4FF).copy(alpha = 0.5f)
            val rightOrb = if (isDark) Color(0xFF6B2A7A).copy(alpha = 0.58f) else Color(0xFFD1A4FF).copy(alpha = 0.45f)
            drawRect(brush = Brush.verticalGradient(colors = listOf(topTint, baseBackground)))
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(leftOrb, Color.Transparent),
                    center = Offset(w * 0.18f, h * 0.30f),
                    radius = w * 0.85f
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(rightOrb, Color.Transparent),
                    center = Offset(w * 0.86f, h * 0.28f),
                    radius = w * 0.80f
                )
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Transparent,
                        0.55f to Color.Transparent,
                        1.0f to baseBackground
                    )
                )
            )
        }
    }
}

private const val AURORA_AGSL = """
    uniform float2 uResolution;
    uniform float uTime;
    uniform float uIsDark;
    uniform float3 uBaseColor;

    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / max(uResolution, float2(1.0));
        float aspect = uResolution.x / max(uResolution.y, 1.0);
        float2 p = float2((uv.x - 0.5) * aspect, uv.y);

        float t = uTime * 0.95;

        // Lightweight domain-warping for silky flowing aurora ribbons
        float2 warp = float2(
            0.14 * sin(p.y * 3.1 + t * 0.85) + 0.06 * cos(p.x * 2.7 - t * 0.65),
            0.10 * cos(p.x * 2.6 - t * 0.72) + 0.05 * sin(p.y * 3.4 + t * 0.90)
        );
        float2 q = p + warp;

        // Three sweeping energy lobes (blue / indigo / violet-magenta)
        float2 c1 = float2(-0.32 * aspect + 0.36 * sin(t * 0.70), 0.22 + 0.14 * cos(t * 0.56));
        float2 c2 = float2( 0.34 * aspect + 0.34 * cos(t * 0.62 + 1.2), 0.20 + 0.16 * sin(t * 0.50 + 0.6));
        float2 c3 = float2( 0.02 * aspect + 0.44 * sin(t * 0.46 + 2.6), 0.42 + 0.13 * cos(t * 0.68 + 1.1));

        float g1 = exp(-dot(q - c1, q - c1) * 2.35);
        float g2 = exp(-dot(q - c2, q - c2) * 2.55);
        float g3 = exp(-dot(q - c3, q - c3) * 2.15);

        // Moving silk highlight ribbon across upper hero
        float ribbon = 0.5 + 0.5 * sin(q.x * 2.9 + q.y * 2.2 - t * 1.05);
        float ribbonMask = pow(ribbon, 1.8) * (1.0 - smoothstep(0.45, 0.92, uv.y));

        // Dark mode: deep HyperOS 4 midnight ocean blue + indigo + magenta glow
        float3 darkBase = float3(0.030, 0.036, 0.088);
        float3 darkCol1 = float3(0.085, 0.295, 0.760);
        float3 darkCol2 = float3(0.490, 0.165, 0.600);
        float3 darkCol3 = float3(0.215, 0.205, 0.690);
        float3 darkMix = darkBase
            + darkCol1 * g1 * 0.88
            + darkCol2 * g2 * 0.82
            + darkCol3 * g3 * 0.66
            + float3(0.06, 0.055, 0.16) * ribbonMask;

        // Light mode: luminous Monet sky-blue + lavender + blush mist
        float3 lightBase = float3(0.952, 0.960, 0.992);
        float3 lightCol1 = float3(0.560, 0.735, 0.995);
        float3 lightCol2 = float3(0.840, 0.665, 0.985);
        float3 lightCol3 = float3(0.680, 0.710, 0.990);
        float3 lightMix = lightBase;
        lightMix = mix(lightMix, lightCol1, clamp(g1 * 0.68, 0.0, 0.78));
        lightMix = mix(lightMix, lightCol2, clamp(g2 * 0.62, 0.0, 0.74));
        lightMix = mix(lightMix, lightCol3, clamp(g3 * 0.46, 0.0, 0.56));
        lightMix = mix(lightMix, float3(0.90, 0.84, 1.0), ribbonMask * 0.28);

        float3 aurora = mix(lightMix, darkMix, uIsDark);

        // Smooth fade into the host page background near the bottom edge
        float fade = smoothstep(0.48, 0.98, uv.y);
        float3 finalCol = mix(aurora, uBaseColor, fade);
        return half4(half3(finalCol), 1.0);
    }
"""

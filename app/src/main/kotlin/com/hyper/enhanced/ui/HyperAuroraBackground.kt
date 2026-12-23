package com.hyper.enhanced.ui

import android.graphics.RuntimeShader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.luminance

/**
 * Dynamic GPU-rendered aurora gradient inspired by HyperOS 4 "My Device" & SuperLyric header.
 * Runs via AGSL RuntimeShader (Android 14+ / API 34+) and pauses frame ticks when [animate] is false.
 */
@Composable
fun HyperAuroraBackground(
    baseBackground: Color,
    animate: Boolean,
    modifier: Modifier = Modifier
) {
    val isDark = baseBackground.luminance() < 0.5f
    var timeSec by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        var startNanos = -1L
        val baseTime = timeSec
        while (true) {
            withFrameNanos { frameNanos ->
                if (startNanos < 0L) startNanos = frameNanos
                timeSec = baseTime + ((frameNanos - startNanos) / 1_000_000_000f)
            }
        }
    }

    val shader = remember {
        runCatching { RuntimeShader(AURORA_AGSL) }.getOrNull()
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        if (shader != null) {
            val w = size.width.coerceAtLeast(1f)
            val h = size.height.coerceAtLeast(1f)
            shader.setFloatUniform("uResolution", w, h)
            shader.setFloatUniform("uTime", timeSec)
            shader.setFloatUniform("uIsDark", if (isDark) 1f else 0f)
            shader.setFloatUniform(
                "uBaseColor",
                baseBackground.red,
                baseBackground.green,
                baseBackground.blue
            )
            val brush = ShaderBrush(shader)
            drawRect(brush = brush)
        } else {
            // Static multi-layered radial fallback if RuntimeShader is unavailable
            val topTint = if (isDark) Color(0xFF141840) else Color(0xFFDCE6FF)
            val leftOrb = if (isDark) Color(0xFF1E3C96).copy(alpha = 0.65f) else Color(0xFF8AB4FF).copy(alpha = 0.5f)
            val rightOrb = if (isDark) Color(0xFF6B2A7A).copy(alpha = 0.58f) else Color(0xFFD1A4FF).copy(alpha = 0.45f)
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(topTint, baseBackground)
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(leftOrb, Color.Transparent),
                    center = Offset(size.width * 0.18f, size.height * 0.30f),
                    radius = size.width * 0.85f
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(rightOrb, Color.Transparent),
                    center = Offset(size.width * 0.86f, size.height * 0.28f),
                    radius = size.width * 0.80f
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

        float t = uTime * 0.42;

        // Four gently orbiting aurora energy blobs (HyperOS 4 blue / indigo / violet / magenta palette)
        float2 c1 = float2(-0.34 * aspect + 0.16 * sin(t * 0.90), 0.20 + 0.08 * cos(t * 0.72));
        float2 c2 = float2( 0.36 * aspect + 0.15 * cos(t * 0.78), 0.16 + 0.10 * sin(t * 0.65));
        float2 c3 = float2( 0.04 * aspect + 0.22 * sin(t * 0.55 + 1.4), 0.40 + 0.09 * cos(t * 0.83));
        float2 c4 = float2( 0.26 * aspect + 0.18 * sin(t * 0.63 + 2.8), 0.56 + 0.07 * sin(t * 0.91));

        float g1 = exp(-dot(p - c1, p - c1) * 2.9);
        float g2 = exp(-dot(p - c2, p - c2) * 3.1);
        float g3 = exp(-dot(p - c3, p - c3) * 2.6);
        float g4 = exp(-dot(p - c4, p - c4) * 3.4);

        // Dark mode: deep midnight blue-violet HyperOS "My Device" glow
        float3 darkBase = float3(0.032, 0.038, 0.092);
        float3 darkCol1 = float3(0.098, 0.245, 0.620); // royal ocean blue
        float3 darkCol2 = float3(0.380, 0.150, 0.490); // twilight violet-magenta
        float3 darkCol3 = float3(0.190, 0.185, 0.580); // deep indigo
        float3 darkCol4 = float3(0.450, 0.185, 0.440); // soft plum aura

        float3 darkMix = darkBase
            + darkCol1 * g1 * 0.78
            + darkCol2 * g2 * 0.72
            + darkCol3 * g3 * 0.55
            + darkCol4 * g4 * 0.36;

        // Subtle animated sheen wave
        float wave = 0.5 + 0.5 * sin(uv.x * 3.2 - uv.y * 2.4 + t * 1.1);
        darkMix += float3(0.03, 0.035, 0.075) * wave * (1.0 - uv.y);

        // Light mode: airy Monet lavender-periwinkle mist
        float3 lightBase = float3(0.955, 0.962, 0.992);
        float3 lightCol1 = float3(0.640, 0.765, 0.985);
        float3 lightCol2 = float3(0.840, 0.715, 0.975);
        float3 lightCol3 = float3(0.730, 0.745, 0.980);
        float3 lightCol4 = float3(0.920, 0.760, 0.930);

        float3 lightMix = lightBase;
        lightMix = mix(lightMix, lightCol1, clamp(g1 * 0.62, 0.0, 0.72));
        lightMix = mix(lightMix, lightCol2, clamp(g2 * 0.58, 0.0, 0.68));
        lightMix = mix(lightMix, lightCol3, clamp(g3 * 0.42, 0.0, 0.50));
        lightMix = mix(lightMix, lightCol4, clamp(g4 * 0.32, 0.0, 0.40));

        float3 aurora = mix(lightMix, darkMix, uIsDark);

        // Smooth fade into the host page background near the bottom edge
        float fade = smoothstep(0.46, 0.98, uv.y);
        float3 finalCol = mix(aurora, uBaseColor, fade);
        return half4(half3(finalCol), 1.0);
    }
"""

/*
 * Dynamic concentric-arc logo geometry and animation timings ported from
 * Hybrid Mount (https://github.com/Hybrid-Mount/meta-hybrid_mount)
 *   - webui/src/components/DynamicLogo.vue (SPDX-License-Identifier: Apache-2.0)
 * Adapted to Jetpack Compose AGSL RuntimeShader (same-coordinate aurora window cutout,
 * zero outer glow, zero directional rays) for HyperEnhanced.
 */
package com.hyper.enhanced.ui

import android.graphics.RuntimeShader
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

@Composable
fun HyperDynamicLogo(
    auroraState: HyperAuroraState,
    rootOriginProvider: () -> Offset,
    showTrack: Boolean,
    opacityPercent: Int,
    animate: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 132.dp
) {
    val context = LocalContext.current
    val animationsEnabled = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) != 0f
        }.getOrDefault(true)
    }
    val shader = remember { runCatching { RuntimeShader(DYNAMIC_LOGO_AGSL) }.getOrNull() }
    val elapsedSec = remember { mutableFloatStateOf(1.4f) }
    val logoPosInRoot = remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(animate, animationsEnabled) {
        if (!animate || !animationsEnabled) return@LaunchedEffect
        var lastNanos = -1L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos < 0L) {
                    lastNanos = frameNanos
                    return@withFrameNanos
                }
                val dt = ((frameNanos - lastNanos) * 1.0e-9).toFloat().coerceIn(0f, 0.05f)
                lastNanos = frameNanos
                elapsedSec.floatValue += dt
            }
        }
    }

    val slitAlpha = (opacityPercent.coerceIn(0, 100) / 100f)
    val fallbackPrimary = MiuixTheme.colorScheme.primary
    val fallbackSecondary = MiuixTheme.colorScheme.secondary
    val fallbackTertiary = MiuixTheme.colorScheme.primaryVariant

    Canvas(
        modifier = modifier
            .size(size)
            .onGloballyPositioned { coords ->
                logoPosInRoot.value = coords.positionInRoot()
            }
    ) {
        // Read aurora frame tick strictly in draw phase for zero recomposition
        @Suppress("UNUSED_VARIABLE")
        val tick = auroraState.frameTick.longValue
        val tSec = elapsedSec.floatValue
        val outerRotRad = (((tSec / 12f) % 1f) * 2f * PI).toFloat()
        val midEased = sampleCubicBezier(0.42f, 0f, 0.58f, 1f, (tSec / 8f) % 1f)
        val midRotRad = (-midEased * 2f * PI).toFloat()
        val innerEased = sampleCubicBezier(0.4f, 0f, 0.2f, 1f, (tSec / 4f) % 1f)
        val innerRotRad = (innerEased * 2f * PI).toFloat()
        val pulsePhase = 0.5f - 0.5f * cos((((tSec / 2f) % 1f) * 2f * PI).toFloat())
        val coreScale = 1.0f - 0.1f * pulsePhase

        val screenW = auroraState.viewWidth.toFloat().coerceAtLeast(1f)
        val screenH = auroraState.viewHeight.toFloat().coerceAtLeast(1f)

        if (shader != null && this.size.width > 0f && this.size.height > 0f) {
            val rootOrigin = rootOriginProvider()
            val localOrigin = logoPosInRoot.value - rootOrigin
            val preset = auroraState.preset

            shader.setFloatUniform("uLogoSize", this.size.width, this.size.height)
            shader.setFloatUniform("uOrigin", localOrigin.x, localOrigin.y)
            shader.setFloatUniform("uScreenRes", screenW, screenH)
            shader.setFloatUniform("uBound", auroraState.uBound)
            shader.setFloatUniform("uTranslateY", preset.uTranslateY)
            shader.setFloatUniform("uPoints", preset.uPoints)
            shader.setFloatUniform("uColors", auroraState.uColors)
            shader.setFloatUniform("uAnimTime", auroraState.animTime)
            shader.setFloatUniform("uNoiseScale", preset.uNoiseScale)
            shader.setFloatUniform("uPointOffset", preset.uPointOffset)
            shader.setFloatUniform("uPointRadiusMulti", preset.uPointRadiusMulti)
            shader.setFloatUniform("uSaturateOffset", preset.uSaturateOffset)
            shader.setFloatUniform("uLightOffset", preset.uLightOffset)
            shader.setFloatUniform("uOuterRot", outerRotRad)
            shader.setFloatUniform("uMidRot", midRotRad)
            shader.setFloatUniform("uInnerRot", innerRotRad)
            shader.setFloatUniform("uCoreScale", coreScale)
            shader.setFloatUniform("uIsDark", if (auroraState.isDarkMode) 1f else 0f)
            shader.setFloatUniform("uShowTrack", if (showTrack) 1f else 0f)
            shader.setFloatUniform("uSlitAlpha", slitAlpha)

            drawRect(brush = ShaderBrush(shader), size = this.size)
        } else {
            // Pure Canvas fallback when RuntimeShader is unavailable
            val s = this.size.minDimension / 120f
            val cx = this.size.width * 0.5f
            val cy = this.size.height * 0.5f
            if (showTrack) {
                listOf(50f, 38f, 26f).forEach { r ->
                    drawCircle(
                        color = fallbackSecondary.copy(alpha = 0.25f),
                        radius = r * s,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.2f * s)
                    )
                }
            }
            val outerDeg = (outerRotRad * 180f / PI).toFloat()
            val midDeg = (midRotRad * 180f / PI).toFloat()
            val innerDeg = (innerRotRad * 180f / PI).toFloat()

            rotate(degrees = outerDeg, pivot = Offset(cx, cy)) {
                drawArc(
                    color = fallbackTertiary.copy(alpha = slitAlpha),
                    startAngle = -90f,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset(cx - 50f * s, cy - 50f * s),
                    size = Size(100f * s, 100f * s),
                    style = Stroke(width = 4.5f * s, cap = StrokeCap.Round)
                )
            }
            rotate(degrees = midDeg, pivot = Offset(cx, cy)) {
                drawArc(
                    color = fallbackSecondary.copy(alpha = slitAlpha),
                    startAngle = 90f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(cx - 38f * s, cy - 38f * s),
                    size = Size(76f * s, 76f * s),
                    style = Stroke(width = 5.5f * s, cap = StrokeCap.Round)
                )
            }
            rotate(degrees = innerDeg, pivot = Offset(cx, cy)) {
                drawArc(
                    color = fallbackPrimary.copy(alpha = slitAlpha),
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(cx - 26f * s, cy - 26f * s),
                    size = Size(52f * s, 52f * s),
                    style = Stroke(width = 6.4f * s, cap = StrokeCap.Round)
                )
            }
            drawCircle(
                color = fallbackPrimary.copy(alpha = slitAlpha),
                radius = 10f * coreScale * s,
                center = Offset(cx, cy)
            )
        }
    }
}

private fun sampleCubicBezier(x1: Float, y1: Float, x2: Float, y2: Float, x: Float): Float {
    if (x <= 0f) return 0f
    if (x >= 1f) return 1f
    var t = x
    for (i in 0 until 6) {
        val mt = 1f - t
        val bx = 3f * mt * mt * t * x1 + 3f * mt * t * t * x2 + t * t * t
        val dbx = 3f * mt * mt * x1 + 6f * mt * t * (x2 - x1) + 3f * t * t * (1f - x2)
        if (abs(dbx) < 1e-5f) break
        t = (t - (bx - x) / dbx).coerceIn(0f, 1f)
    }
    val mt = 1f - t
    return 3f * mt * mt * t * y1 + 3f * mt * t * t * y2 + t * t * t
}

private const val DYNAMIC_LOGO_AGSL = """
    uniform vec2 uLogoSize;
    uniform vec2 uOrigin;
    uniform vec2 uScreenRes;
    uniform vec4 uBound;
    uniform float uTranslateY;
    uniform vec3 uPoints[4];
    uniform vec4 uColors[4];
    uniform float uAnimTime;
    uniform float uNoiseScale;
    uniform float uPointOffset;
    uniform float uPointRadiusMulti;
    uniform float uSaturateOffset;
    uniform float uLightOffset;
    uniform float uOuterRot;
    uniform float uMidRot;
    uniform float uInnerRot;
    uniform float uCoreScale;
    uniform float uIsDark;
    uniform float uShowTrack;
    uniform float uSlitAlpha;

    vec2 rot2(vec2 p, float a) {
        float c = cos(a);
        float s = sin(a);
        return vec2(c * p.x - s * p.y, s * p.x + c * p.y);
    }

    float sdArc(vec2 p, float scSin, float scCos, float ra, float rb) {
        p.x = abs(p.x);
        float k = (scCos * p.x > scSin * p.y) ? dot(p, vec2(scSin, scCos)) : length(p);
        return sqrt(max(0.0, dot(p, p) + ra * ra - 2.0 * ra * k)) - rb;
    }

    vec3 rgb2hsv(vec3 c) {
        vec4 K = vec4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
        vec4 p = mix(vec4(c.bg, K.wz), vec4(c.gb, K.xy), step(c.b, c.g));
        vec4 q = mix(vec4(p.xyw, c.r), vec4(c.r, p.yzx), step(p.x, c.r));
        float d = q.x - min(q.w, q.y);
        float e = 1.0e-10;
        return vec3(abs(q.z + (q.w - q.y) / (6.0 * d + e)), d / (q.x + e), q.x);
    }

    vec3 hsv2rgb(vec3 c) {
        vec4 K = vec4(1.0, 2.0 / 3.0, 1.0 / 3.0, 3.0);
        vec3 p = abs(fract(c.xxx + K.xyz) * 6.0 - K.www);
        return c.z * mix(K.xxx, clamp(p - K.xxx, 0.0, 1.0), c.y);
    }

    float hash(vec2 p) {
        vec3 p3 = fract(vec3(p.xyx) * 0.13);
        p3 += dot(p3, p3.yzx + 3.333);
        return fract((p3.x + p3.y) * p3.z);
    }

    float perlin(vec2 x) {
        vec2 i = floor(x);
        vec2 f = fract(x);
        float a = hash(i);
        float b = hash(i + vec2(1.0, 0.0));
        float c = hash(i + vec2(0.0, 1.0));
        float d = hash(i + vec2(1.0, 1.0));
        vec2 u = f * f * (3.0 - 2.0 * f);
        return mix(a, b, u.x) + (c - a) * u.y * (1.0 - u.x) + (d - b) * u.x * u.y;
    }

    // Evaluates exact same aurora RGB as HyperAuroraBackground.kt at screen coordinate
    vec3 evalBackgroundAurora(vec2 screenCoord) {
        vec2 screenUv = screenCoord / max(uScreenRes, vec2(1.0));
        vec2 vUv = vec2(screenUv.x, 1.0 - screenUv.y);
        vec2 uv = vUv - vec2(0.0, uTranslateY);
        uv = (uv - uBound.xy) / max(uBound.zw, vec2(0.0001));

        vec4 color = vec4(0.0);
        float noiseValue = perlin(vUv * uNoiseScale + vec2(-uAnimTime, -uAnimTime));

        for (int i = 0; i < 4; i++) {
            vec4 pointColor = uColors[i];
            pointColor.rgb *= pointColor.a;
            vec2 point = uPoints[i].xy;
            float rad = uPoints[i].z * uPointRadiusMulti;

            point.x += sin(uAnimTime + point.y) * uPointOffset;
            point.y += cos(uAnimTime + point.x) * uPointOffset;

            float d = distance(uv, point);
            float pct = smoothstep(rad, 0.0, d);

            color.rgb = mix(color.rgb, pointColor.rgb, pct);
            color.a = mix(color.a, pointColor.a, pct);
        }

        float oppositeNoise = smoothstep(0.0, 1.0, noiseValue);
        vec3 unpremul = color.rgb / max(color.a, 0.0001);
        vec3 hsv = rgb2hsv(unpremul);
        hsv.y = mix(hsv.y, 0.0, oppositeNoise * uSaturateOffset);
        return clamp(hsv2rgb(hsv) + oppositeNoise * uLightOffset, 0.0, 1.0);
    }

    // Exact DynamicLogo.vue window slits SDF in y-down normalized space (radius 60 -> 1.0)
    float slitSdf(vec2 p) {
        // Outer arc: r=50, -90..0 deg (center at +45 deg top-right = (+1,-1)), clockwise
        vec2 pOut = rot2(p, -uOuterRot);
        vec2 aOut = rot2(pOut, -2.3561945);
        float dOut = sdArc(aOut, sin(0.7853982), cos(0.7853982), 50.0 / 60.0, 2.25 / 60.0);

        // Mid arc: r=38, 90..270 deg (left semicircle center = (-1,0)), counter-clockwise
        vec2 pMid = rot2(p, -uMidRot);
        vec2 aMid = rot2(pMid, 1.5707963);
        float dMid = sdArc(aMid, sin(1.5707963), cos(1.5707963), 38.0 / 60.0, 2.75 / 60.0);

        // Inner arc: r=26, 180..360 deg (top semicircle center = (0,-1)), clockwise
        vec2 pIn = rot2(p, -uInnerRot);
        vec2 aIn = -pIn;
        float dIn = sdArc(aIn, sin(1.5707963), cos(1.5707963), 26.0 / 60.0, 3.20 / 60.0);

        // Center pulsing core: r=10 * uCoreScale
        float dCore = length(p) - (10.0 / 60.0) * uCoreScale;
        return min(min(dOut, dMid), min(dIn, dCore));
    }

    float trackSdf(vec2 p) {
        float r = length(p);
        return min(min(abs(r - 50.0 / 60.0), abs(r - 38.0 / 60.0)), abs(r - 26.0 / 60.0)) - 0.55 / 60.0;
    }

    half4 main(vec2 fragCoord) {
        float radiusPx = min(uLogoSize.x, uLogoSize.y) * 0.5;
        vec2 center = uLogoSize * 0.5;
        vec2 p = (fragCoord - center) / max(radiusPx, 1.0);

        float dSlit = slitSdf(p);
        float dTrack = trackSdf(p);
        float aa = 1.35 / max(radiusPx, 1.0);

        float slitMask = smoothstep(aa, -aa, dSlit);
        float trackMask = smoothstep(aa, -aa, dTrack) * 0.26;

        float trackA = trackMask * uShowTrack;
        float slitA = slitMask * uSlitAlpha;

        if (trackA <= 0.001 && slitA <= 0.001) {
            return half4(0.0);
        }

        vec3 auroraRgb = evalBackgroundAurora(uOrigin + fragCoord);
        vec3 slitRgb;
        vec3 trackRgb;
        if (uIsDark > 0.5) {
            slitRgb = clamp(auroraRgb * 1.18 + vec3(0.06), 0.0, 1.0);
            trackRgb = clamp(auroraRgb * 1.05, 0.0, 1.0);
        } else {
            float luma = dot(auroraRgb, vec3(0.299, 0.587, 0.114));
            vec3 saturated = clamp(mix(vec3(luma), auroraRgb, 1.85), 0.0, 1.0);
            slitRgb = clamp(saturated * 0.62, 0.0, 1.0);
            trackRgb = slitRgb;
        }

        // Standard premultiplied alpha composite: track behind slit
        vec3 rgb = trackRgb * trackA;
        float a = trackA;
        rgb = slitRgb * slitA + rgb * (1.0 - slitA);
        a = slitA + a * (1.0 - slitA);

        return half4(clamp(rgb, 0.0, 1.0), clamp(a, 0.0, 1.0));
    }
"""

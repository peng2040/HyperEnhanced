/*
 * BgEffect AGSL shader, parameter sets, and controller adapted from HyperCeiler
 * (https://github.com/ReChronoRain/HyperCeiler)
 * Copyright (C) ReChronoRain / HyperCeiler Contributors
 * OS3_PHONE_LIGHT / OS3_PHONE_DARK presets ported verbatim from compose-miuix-ui/miuix
 * (https://github.com/compose-miuix-ui/miuix, Apache-2.0, Copyright 2026 compose-miuix-ui contributors).
 * Modified for HyperEnhanced Compose integration (2026-12-23):
 *   - Pure Compose Box + clipped graphicsLayer.renderEffect(asComposeRenderEffect())
 *     so HorizontalPager(beyondViewportPageCount = 2) strictly clips the aurora
 *     to the About page with zero AndroidView bleed or recomposition per frame.
 *   - Removed unbound uTex/uTexBitmap sampler uniforms and guarded zero-alpha division.
 *   - Added smooth bottom fade into the host page background color.
 *   - Exposed shared HyperAuroraState (2026-12-26) so HyperDynamicLogo samples the exact
 *     same coordinates, palette, and animation clock as the aurora background.
 *
 * Licensed under GNU AGPL-3.0 (compatible with GPL-3.0 section 13).
 */
package com.hyper.enhanced.design

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.floor

@Stable
data class HyperAuroraMonetColors(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color
)

@Composable
fun rememberHyperAuroraState(): HyperAuroraState = remember { HyperAuroraState() }

@Composable
fun HyperAuroraBackground(
    baseBackground: Color,
    animate: Boolean,
    heroHeightDp: Dp = 440.dp,
    monetColors: HyperAuroraMonetColors? = null,
    state: HyperAuroraState = rememberHyperAuroraState(),
    modifier: Modifier = Modifier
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
    val isDark = baseBackground.luminance() < 0.5f
    val heroHeightPx = with(LocalDensity.current) { heroHeightDp.toPx() }

    // Push config after composition succeeds to avoid mutating MutableState during composition
    SideEffect {
        state.configure(
            isDark = isDark,
            baseBackground = baseBackground,
            heroHeightPx = heroHeightPx,
            monetColors = monetColors
        )
    }

    // Tick shader uniforms strictly inside the graphicsLayer/draw phase (~60fps cap, zero recomposition)
    LaunchedEffect(animate, animationsEnabled, state) {
        if (!animate || !animationsEnabled) {
            state.publishCurrentFrame()
            return@LaunchedEffect
        }
        var lastFrameNanos = -1L
        var lastEmitNanos = -1L
        state.publishCurrentFrame()
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos < 0L) {
                    lastFrameNanos = frameNanos
                    lastEmitNanos = frameNanos
                    return@withFrameNanos
                }
                val dt = ((frameNanos - lastFrameNanos) * 1.0e-9).toFloat().coerceIn(0f, 0.05f)
                lastFrameNanos = frameNanos
                state.advance(dt)
                if (frameNanos - lastEmitNanos >= 15_500_000L) {
                    lastEmitNanos = frameNanos
                    state.publishCurrentFrame()
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { size ->
                state.updateSize(size.width, size.height)
            }
            .graphicsLayer {
                clip = true
                renderEffect = state.renderEffectState.value
            }
            .drawBehind {
                drawRect(color = baseBackground)
            }
    )
}

internal data class BgEffectPreset(
    val uTranslateY: Float,
    val uPoints: FloatArray,
    val uAlphaMulti: Float,
    val uNoiseScale: Float,
    val uPointOffset: Float,
    val uPointRadiusMulti: Float,
    val uSaturateOffset: Float,
    val uLightOffset: Float,
    val uAlphaOffset: Float,
    val colorInterpPeriod: Float,
    val gradientSpeedChange: Float,
    val gradientSpeedRest: Float,
    val gradientColors1: FloatArray,
    val gradientColors2: FloatArray,
    val gradientColors3: FloatArray
)

private object HyperBgEffectPresets {
    // Official HyperOS 3 presets from compose-miuix-ui/miuix BgEffectConfig.kt (Apache-2.0)
    val PHONE_LIGHT = BgEffectPreset(
        uTranslateY = 0.0f,
        uPoints = floatArrayOf(0.8f, 0.2f, 1.0f, 0.8f, 0.9f, 1.0f, 0.2f, 0.9f, 1.0f, 0.2f, 0.2f, 1.0f),
        uAlphaMulti = 1.0f,
        uNoiseScale = 1.5f,
        uPointOffset = 0.2f,
        uPointRadiusMulti = 1.0f,
        uSaturateOffset = 0.2f,
        uLightOffset = 0.1f,
        uAlphaOffset = 0.5f,
        colorInterpPeriod = 5.0f,
        gradientSpeedChange = 1.6f,
        gradientSpeedRest = 1.05f,
        gradientColors1 = floatArrayOf(
            1.0f, 0.9f, 0.94f, 1.0f,
            1.0f, 0.84f, 0.89f, 1.0f,
            0.97f, 0.73f, 0.82f, 1.0f,
            0.64f, 0.65f, 0.98f, 1.0f
        ),
        gradientColors2 = floatArrayOf(
            0.58f, 0.74f, 1.0f, 1.0f,
            1.0f, 0.9f, 0.93f, 1.0f,
            0.74f, 0.76f, 1.0f, 1.0f,
            0.97f, 0.77f, 0.84f, 1.0f
        ),
        gradientColors3 = floatArrayOf(
            0.98f, 0.86f, 0.9f, 1.0f,
            0.6f, 0.73f, 0.98f, 1.0f,
            0.92f, 0.93f, 1.0f, 1.0f,
            0.56f, 0.69f, 1.0f, 1.0f
        )
    )

    val PHONE_DARK = BgEffectPreset(
        uTranslateY = 0.0f,
        uPoints = floatArrayOf(0.8f, 0.2f, 1.0f, 0.8f, 0.9f, 1.0f, 0.2f, 0.9f, 1.0f, 0.2f, 0.2f, 1.0f),
        uAlphaMulti = 1.0f,
        uNoiseScale = 1.5f,
        uPointOffset = 0.4f,
        uPointRadiusMulti = 1.0f,
        uSaturateOffset = 0.17f,
        uLightOffset = 0.0f,
        uAlphaOffset = 0.5f,
        colorInterpPeriod = 8.0f,
        gradientSpeedChange = 1.0f,
        gradientSpeedRest = 1.0f,
        gradientColors1 = floatArrayOf(
            0.2f, 0.06f, 0.88f, 0.4f,
            0.3f, 0.14f, 0.55f, 0.5f,
            0.0f, 0.64f, 0.96f, 0.5f,
            0.11f, 0.16f, 0.83f, 0.4f
        ),
        gradientColors2 = floatArrayOf(
            0.07f, 0.15f, 0.79f, 0.5f,
            0.62f, 0.21f, 0.67f, 0.5f,
            0.06f, 0.25f, 0.84f, 0.5f,
            0.0f, 0.2f, 0.78f, 0.5f
        ),
        gradientColors3 = floatArrayOf(
            0.58f, 0.3f, 0.74f, 0.4f,
            0.27f, 0.18f, 0.6f, 0.5f,
            0.66f, 0.26f, 0.62f, 0.5f,
            0.12f, 0.16f, 0.7f, 0.6f
        )
    )

    private fun mixRgb(a: Color, b: Color, t: Float): Color = Color(
        red = a.red + (b.red - a.red) * t,
        green = a.green + (b.green - a.green) * t,
        blue = a.blue + (b.blue - a.blue) * t,
        alpha = 1f
    )

    private fun pack4(c0: Color, a0: Float, c1: Color, a1: Float, c2: Color, a2: Float, c3: Color, a3: Float): FloatArray =
        floatArrayOf(
            c0.red, c0.green, c0.blue, a0,
            c1.red, c1.green, c1.blue, a1,
            c2.red, c2.green, c2.blue, a2,
            c3.red, c3.green, c3.blue, a3
        )

    fun buildMonetPreset(isDark: Boolean, monet: HyperAuroraMonetColors): BgEffectPreset {
        val base = if (isDark) PHONE_DARK else PHONE_LIGHT
        val p = monet.primary
        val s = monet.secondary
        val t = monet.tertiary
        return if (isDark) {
            val d1 = mixRgb(p, Color(0xFF0A0D18), 0.32f)
            val d2 = mixRgb(s, Color(0xFF0D0E1B), 0.36f)
            val d3 = mixRgb(t, Color(0xFF100C18), 0.30f)
            val d4 = mixRgb(p, t, 0.48f).let { mixRgb(it, Color(0xFF090C14), 0.36f) }
            base.copy(
                gradientColors1 = pack4(d1, 0.46f, d2, 0.52f, d3, 0.50f, d4, 0.44f),
                gradientColors2 = pack4(d4, 0.50f, d3, 0.52f, d1, 0.48f, d2, 0.50f),
                gradientColors3 = pack4(d3, 0.46f, d1, 0.50f, d2, 0.52f, d4, 0.54f)
            )
        } else {
            val l1 = mixRgb(p, Color.White, 0.62f)
            val l2 = mixRgb(s, Color.White, 0.66f)
            val l3 = mixRgb(t, Color.White, 0.60f)
            val l4 = mixRgb(p, t, 0.50f).let { mixRgb(it, Color.White, 0.68f) }
            base.copy(
                gradientColors1 = pack4(l1, 1.0f, l2, 1.0f, l3, 1.0f, l4, 1.0f),
                gradientColors2 = pack4(l4, 1.0f, l1, 1.0f, l2, 1.0f, l3, 1.0f),
                gradientColors3 = pack4(l3, 1.0f, l4, 1.0f, l1, 1.0f, l2, 1.0f)
            )
        }
    }
}

@Stable
class HyperAuroraState {
    private val shader: RuntimeShader? = runCatching { RuntimeShader(BG_FRAG_AGSL) }.getOrNull()

    internal val uColors = FloatArray(16)
    internal val uBound = floatArrayOf(0.0f, 0.32f, 1.0f, 0.68f)
    internal var preset: BgEffectPreset = HyperBgEffectPresets.PHONE_DARK
        private set
    internal var viewWidth: Int = 0
        private set
    internal var viewHeight: Int = 0
        private set
    internal var animTime: Float = 0f
        private set
    internal var isDarkMode: Boolean = true
        private set
    internal var baseColor: Color = Color.Black
        private set

    internal val renderEffectState = mutableStateOf<ComposeRenderEffect?>(null)
    internal val frameTick = mutableLongStateOf(0L)

    private var configuredDark: Boolean? = null
    private var configuredBaseColor: Color = Color.Unspecified
    private var configuredHeroPx: Float = -1f
    private var configuredMonet: HyperAuroraMonetColors? = null

    private var startColor: FloatArray = preset.gradientColors2
    private var endColor: FloatArray = preset.gradientColors2
    private var cycleCount: Float = 0f
    private var prevPhase: Float = 0f
    private var colorInterpT: Float = 0f
    private var colorInterpElapsed: Float = 0f
    private var colorInterpActive: Boolean = false

    private var gradientSpeed: Float = 1.0f
    private var speedBoostElapsed: Float = 0f
    private var speedBoostActive: Boolean = false

    private var pingPongTime: Float = 0f
    private var timeDirection: Float = 1f

    fun configure(
        isDark: Boolean,
        baseBackground: Color,
        heroHeightPx: Float,
        monetColors: HyperAuroraMonetColors?
    ) {
        val themeChanged = configuredDark != isDark
        val baseChanged = configuredBaseColor != baseBackground
        val heroChanged = abs(configuredHeroPx - heroHeightPx) > 1f
        val monetChanged = configuredMonet != monetColors
        if (!themeChanged && !baseChanged && !heroChanged && !monetChanged) return

        configuredBaseColor = baseBackground
        configuredHeroPx = heroHeightPx
        configuredMonet = monetColors
        isDarkMode = isDark
        baseColor = baseBackground

        if (themeChanged || monetChanged) {
            configuredDark = isDark
            preset = if (monetColors != null) {
                HyperBgEffectPresets.buildMonetPreset(isDark, monetColors)
            } else if (isDark) {
                HyperBgEffectPresets.PHONE_DARK
            } else {
                HyperBgEffectPresets.PHONE_LIGHT
            }
            startColor = preset.gradientColors2
            endColor = preset.gradientColors2
            System.arraycopy(startColor, 0, uColors, 0, 16)
            if (themeChanged) {
                cycleCount = 0f
                prevPhase = 0f
                colorInterpT = 0f
                colorInterpElapsed = 0f
                colorInterpActive = false
                animTime = 0f
                pingPongTime = 0f
                timeDirection = 1f
                gradientSpeed = preset.gradientSpeedRest
                speedBoostActive = false
            }
            pushStaticUniforms()
        }

        if (baseChanged || themeChanged) {
            shader?.setFloatUniform("uBaseColor", baseBackground.red, baseBackground.green, baseBackground.blue)
        }

        if (viewWidth > 0 && viewHeight > 0) {
            pushBoundsUniforms(viewWidth, viewHeight)
            publishCurrentFrame()
        }
    }

    fun updateSize(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        if (viewWidth == w && viewHeight == h) return
        viewWidth = w
        viewHeight = h
        pushBoundsUniforms(w, h)
        publishCurrentFrame()
    }

    fun advance(dt: Float) {
        pingPongTime += dt * timeDirection
        if (timeDirection > 0f && pingPongTime >= 120f) {
            timeDirection = -1f
        } else if (timeDirection < 0f && pingPongTime <= 0f) {
            timeDirection = 1f
        }
        val signedDt = dt * timeDirection
        animTime += signedDt * gradientSpeed
        advanceColorCycle(dt)
    }

    fun publishCurrentFrame() {
        val s = shader
        if (s != null && viewWidth > 0 && viewHeight > 0) {
            s.setFloatUniform("uAnimTime", animTime)
            s.setFloatUniform("uColors", uColors)
            renderEffectState.value = AndroidRenderEffect.createShaderEffect(s).asComposeRenderEffect()
        }
        frameTick.longValue = frameTick.longValue + 1L
    }

    private fun pushStaticUniforms() {
        val s = shader ?: return
        s.setFloatUniform("uTranslateY", preset.uTranslateY)
        s.setFloatUniform("uPoints", preset.uPoints)
        s.setFloatUniform("uColors", uColors)
        s.setFloatUniform("uNoiseScale", preset.uNoiseScale)
        s.setFloatUniform("uPointOffset", preset.uPointOffset)
        s.setFloatUniform("uPointRadiusMulti", preset.uPointRadiusMulti)
        s.setFloatUniform("uSaturateOffset", preset.uSaturateOffset)
        s.setFloatUniform("uLightOffset", preset.uLightOffset)
        s.setFloatUniform("uAlphaMulti", preset.uAlphaMulti)
        s.setFloatUniform("uAlphaOffset", preset.uAlphaOffset)
    }

    private fun pushBoundsUniforms(w: Int, h: Int) {
        val s = shader ?: return
        val fw = w.toFloat()
        val fh = h.toFloat()
        val heroH = if (configuredHeroPx > 0f) configuredHeroPx.coerceAtMost(fh) else fh * 0.55f
        val auroraCoverage = (heroH * 1.24f / fh).coerceIn(0.62f, 0.80f)
        uBound[0] = 0.0f
        uBound[1] = 1.0f - auroraCoverage
        uBound[2] = 1.0f
        uBound[3] = auroraCoverage
        s.setFloatUniform("uResolution", fw, fh)
        s.setFloatUniform("uBound", uBound)
        val fadeStart = (auroraCoverage * 0.72f).coerceIn(0.45f, 0.62f)
        val fadeEnd = (auroraCoverage * 1.22f).coerceIn(0.78f, 0.96f)
        s.setFloatUniform("uFadeStart", fadeStart)
        s.setFloatUniform("uFadeEnd", fadeEnd)
    }

    private fun advanceColorCycle(absDt: Float) {
        val d = (animTime / preset.colorInterpPeriod).toDouble()
        val phase = floor((d - floor(d)) * 2.0).toFloat()
        if (abs(prevPhase - phase) > 0.5f) {
            val step = ((cycleCount % 4f) + 4f) % 4f
            when {
                step < 0.5f -> {
                    startColor = preset.gradientColors2
                    endColor = preset.gradientColors1
                }
                step < 1.5f -> {
                    startColor = preset.gradientColors1
                    endColor = preset.gradientColors2
                }
                step < 2.5f -> {
                    startColor = preset.gradientColors2
                    endColor = preset.gradientColors3
                }
                else -> {
                    startColor = preset.gradientColors3
                    endColor = preset.gradientColors2
                }
            }
            cycleCount += 1f
            colorInterpElapsed = 0f
            colorInterpT = 0f
            colorInterpActive = true
            speedBoostElapsed = 0f
            speedBoostActive = true
            gradientSpeed = preset.gradientSpeedChange
        }
        prevPhase = phase

        if (colorInterpActive) {
            colorInterpElapsed += absDt
            val raw = (colorInterpElapsed / 1.4f).coerceIn(0f, 1f)
            colorInterpT = raw * raw * (3f - 2f * raw)
            if (raw >= 1f) {
                colorInterpActive = false
            }
        }
        if (speedBoostActive) {
            speedBoostElapsed += absDt
            if (speedBoostElapsed >= 0.3f) {
                val settle = ((speedBoostElapsed - 0.3f) / 0.8f).coerceIn(0f, 1f)
                gradientSpeed = preset.gradientSpeedChange +
                    (preset.gradientSpeedRest - preset.gradientSpeedChange) * settle
                if (settle >= 1f) {
                    speedBoostActive = false
                    gradientSpeed = preset.gradientSpeedRest
                }
            }
        }

        for (i in 0 until 16) {
            val start = startColor[i]
            uColors[i] = start + (endColor[i] - start) * colorInterpT
        }
    }
}

private const val BG_FRAG_AGSL = """
    uniform vec2 uResolution;
    uniform float uAnimTime;
    uniform vec4 uBound;
    uniform float uTranslateY;
    uniform vec3 uPoints[4];
    uniform vec4 uColors[4];
    uniform float uAlphaMulti;
    uniform float uNoiseScale;
    uniform float uPointOffset;
    uniform float uPointRadiusMulti;
    uniform float uSaturateOffset;
    uniform float uLightOffset;
    uniform float uAlphaOffset;
    uniform vec3 uBaseColor;
    uniform float uFadeStart;
    uniform float uFadeEnd;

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

    float gradientNoise(in vec2 uv) {
        return fract(52.9829189 * fract(dot(uv, vec2(0.06711056, 0.00583715))));
    }

    vec4 main(vec2 fragCoord) {
        vec2 screenUv = fragCoord / max(uResolution, vec2(1.0));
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
        vec3 rgb = hsv2rgb(hsv) + oppositeNoise * uLightOffset;

        float a = clamp(color.a, 0.0, 1.0) * uAlphaMulti;
        vec3 composited = mix(uBaseColor, rgb, a);

        // Gentle anti-banding dither matching HyperCeiler
        composited += (4.0 / 255.0) * gradientNoise(fragCoord.xy) - (2.0 / 255.0);

        // Smooth fade downward into host background color
        float fade = smoothstep(uFadeStart, uFadeEnd, screenUv.y);
        vec3 finalRgb = mix(clamp(composited, 0.0, 1.0), uBaseColor, fade);
        return vec4(finalRgb, 1.0);
    }
"""

/*
 * BgEffect AGSL shader, parameter sets, and controller adapted from HyperCeiler
 * (https://github.com/ReChronoRain/HyperCeiler)
 * Copyright (C) ReChronoRain / HyperCeiler Contributors
 * Modified for HyperEnhanced Compose integration (2026-12-23):
 *   - Wrapped in native Android View using RenderEffect.createShaderEffect(RuntimeShader)
 *     driven by postOnAnimation outside Compose recomposition.
 *   - Removed unbound uTex/uTexBitmap sampler uniforms and guarded zero-alpha division.
 *   - Added smooth bottom fade into the host page background color.
 *
 * Licensed under GNU AGPL-3.0 (compatible with GPL-3.0 section 13).
 */
package com.hyper.enhanced.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.abs
import kotlin.math.floor

@Composable
fun HyperAuroraBackground(
    baseBackground: Color,
    animate: Boolean,
    heroHeightDp: Dp = 360.dp,
    modifier: Modifier = Modifier
) {
    val isDark = baseBackground.luminance() < 0.5f
    val baseArgb = baseBackground.toArgb()
    val heroHeightPx = with(LocalDensity.current) { heroHeightDp.toPx() }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            HyperBgEffectView(ctx).apply {
                configure(isDark = isDark, baseArgb = baseArgb, heroHeightPx = heroHeightPx)
                setRunning(animate)
            }
        },
        update = { view ->
            view.configure(isDark = isDark, baseArgb = baseArgb, heroHeightPx = heroHeightPx)
            view.setRunning(animate)
        },
        onRelease = { view ->
            view.stop()
        }
    )
}

private data class BgEffectPreset(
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
        uAlphaMulti = 1.25f,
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
}

private class HyperBgEffectView(context: Context) : View(context), Runnable {

    private val shader: RuntimeShader? = runCatching { RuntimeShader(BG_FRAG_AGSL) }.getOrNull()
    private val uColors = FloatArray(16)
    private val uBound = floatArrayOf(0.0f, 0.4489f, 1.0f, 0.5511f)

    private var preset: BgEffectPreset = HyperBgEffectPresets.PHONE_DARK
    private var configuredDark: Boolean? = null
    private var configuredBaseArgb: Int = 0
    private var configuredHeroPx: Float = -1f

    private var startColor: FloatArray = preset.gradientColors2
    private var endColor: FloatArray = preset.gradientColors2
    private var cycleCount: Float = 0f
    private var prevPhase: Float = 0f
    private var colorInterpT: Float = 0f
    private var colorInterpElapsed: Float = 0f
    private var colorInterpActive: Boolean = false

    private var animTime: Float = 0f
    private var gradientSpeed: Float = 1.0f
    private var speedBoostElapsed: Float = 0f
    private var speedBoostActive: Boolean = false

    private var pingPongTime: Float = 0f
    private var timeDirection: Float = 1f
    private var lastFrameNanos: Long = -1L

    private var running: Boolean = false
    private var disposed: Boolean = false

    init {
        setWillNotDraw(false)
    }

    fun configure(isDark: Boolean, baseArgb: Int, heroHeightPx: Float) {
        val themeChanged = configuredDark != isDark
        val baseChanged = configuredBaseArgb != baseArgb
        val heroChanged = abs(configuredHeroPx - heroHeightPx) > 1f

        if (!themeChanged && !baseChanged && !heroChanged) return

        configuredBaseArgb = baseArgb
        configuredHeroPx = heroHeightPx

        if (themeChanged) {
            configuredDark = isDark
            preset = if (isDark) HyperBgEffectPresets.PHONE_DARK else HyperBgEffectPresets.PHONE_LIGHT
            startColor = preset.gradientColors2
            endColor = preset.gradientColors2
            System.arraycopy(startColor, 0, uColors, 0, 16)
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
            pushStaticUniforms()
        }

        if (baseChanged || themeChanged) {
            val r = ((baseArgb ushr 16) and 0xFF) / 255f
            val g = ((baseArgb ushr 8) and 0xFF) / 255f
            val b = (baseArgb and 0xFF) / 255f
            shader?.setFloatUniform("uBaseColor", r, g, b)
        }

        if (width > 0 && height > 0) {
            updateBoundsAndResolution(width, height)
            applyRenderEffect()
        }
    }

    fun setRunning(shouldRun: Boolean) {
        if (disposed) return
        if (running == shouldRun) return
        running = shouldRun
        removeCallbacks(this)
        if (shouldRun) {
            lastFrameNanos = System.nanoTime()
            if (width > 0 && height > 0) {
                updateBoundsAndResolution(width, height)
                applyRenderEffect()
            }
            postOnAnimation(this)
        } else {
            lastFrameNanos = -1L
            if (width > 0 && height > 0) {
                applyRenderEffect()
            }
        }
    }

    fun stop() {
        disposed = true
        running = false
        removeCallbacks(this)
        setRenderEffect(null)
    }

    override fun onDraw(canvas: Canvas) {
        // RenderEffect.createShaderEffect requires non-empty bounds; base color fills the hardware layer
        canvas.drawColor(configuredBaseArgb)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            updateBoundsAndResolution(w, h)
            applyRenderEffect()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        disposed = false
        if (width > 0 && height > 0) {
            updateBoundsAndResolution(width, height)
            applyRenderEffect()
        }
        if (running) {
            lastFrameNanos = System.nanoTime()
            removeCallbacks(this)
            postOnAnimation(this)
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(this)
        setRenderEffect(null)
        super.onDetachedFromWindow()
    }

    override fun run() {
        if (disposed || !running) return
        val now = System.nanoTime()
        if (lastFrameNanos < 0L) {
            lastFrameNanos = now
            postOnAnimation(this)
            return
        }
        val dt = ((now - lastFrameNanos) * 1.0e-9).toFloat().coerceIn(0f, 0.05f)
        lastFrameNanos = now

        // Ping-pong timeline [0..120s] matching HyperCeiler BgEffectController
        pingPongTime += dt * timeDirection
        if (timeDirection > 0f && pingPongTime >= 120f) {
            timeDirection = -1f
        } else if (timeDirection < 0f && pingPongTime <= 0f) {
            timeDirection = 1f
        }

        if (width > 0 && height > 0) {
            updateMaterials(dt * timeDirection, dt)
            applyRenderEffect()
        }
        postOnAnimation(this)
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

    private fun updateBoundsAndResolution(w: Int, h: Int) {
        val s = shader ?: return
        val fw = w.toFloat()
        val fh = h.toFloat()
        val heroH = if (configuredHeroPx > 0f) configuredHeroPx.coerceAtMost(fh) else fh * 0.55f
        val auroraCoverage = (heroH * 1.24f / fh).coerceIn(0.62f, 0.80f)
        // Spread the aurora field across the full width and ~68% height so it softly frames the first card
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

    private fun updateMaterials(signedDt: Float, absDt: Float) {
        val s = shader ?: return
        animTime += signedDt * gradientSpeed
        advanceColorCycle(absDt)
        s.setFloatUniform("uAnimTime", animTime)
        s.setFloatUniform("uColors", uColors)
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
            // Smooth cubic easing mimicking FolmeEase spring settling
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

    private fun applyRenderEffect() {
        val s = shader ?: return
        setRenderEffect(RenderEffect.createShaderEffect(s))
        invalidate()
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

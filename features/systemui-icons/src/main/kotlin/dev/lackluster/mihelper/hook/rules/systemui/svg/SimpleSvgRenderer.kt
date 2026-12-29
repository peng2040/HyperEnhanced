/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Adapted from XiaomiHelper StackedMobileIconUtils
 * Copyright (C) 2025 HowieHChen, howie.dev@outlook.com
 */
package dev.lackluster.mihelper.hook.rules.systemui.svg

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Picture
import dev.lackluster.mihelper.hook.rules.systemui.svg.SimpleSvgParser.PathCommand
import kotlin.math.roundToInt

/**
 * Zero-dependency Android [Picture] renderer backed by [SimpleSvgParser].
 * Replaces `com.caverock:androidsvg-aar` for built-in signal & Wi-Fi SVG assets.
 */
internal object SimpleSvgRenderer {

    private data class CompiledPath(val id: String, val path: Path)

    private fun compile(svg: String): Pair<SimpleSvgParser.SvgDocument, List<CompiledPath>>? {
        val doc = SimpleSvgParser.parse(svg) ?: return null
        val compiled = doc.paths.map { element ->
            CompiledPath(
                id = element.id,
                path = buildAndroidPath(element.pathData, element.evenOdd)
            )
        }
        return doc to compiled
    }

    private fun renderPicture(
        doc: SimpleSvgParser.SvgDocument,
        paths: List<CompiledPath>,
        alphaForId: (String) -> Float?
    ): Picture {
        val width = doc.viewBoxWidth.roundToInt().coerceAtLeast(1)
        val height = doc.viewBoxHeight.roundToInt().coerceAtLeast(1)
        val picture = Picture()
        val canvas = picture.beginRecording(width, height)
        if (doc.viewBoxX != 0f || doc.viewBoxY != 0f) {
            canvas.translate(-doc.viewBoxX, -doc.viewBoxY)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        for (compiled in paths) {
            val alpha = alphaForId(compiled.id) ?: continue
            paint.alpha = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
            if (paint.alpha > 0) {
                canvas.drawPath(compiled.path, paint)
            }
        }
        picture.endRecording()
        return picture
    }

    fun generateSingleSignalPictures(
        svg: String,
        pictureCache: MutableMap<String, Picture>,
        alphaFg: Float,
        alphaBg: Float,
        alphaError: Float
    ): Boolean {
        if (!SimpleSvgParser.validateSingleSignalSvg(svg)) return false
        val (doc, paths) = compile(svg) ?: return false
        for (level in -1..4) {
            pictureCache[level.toString()] = renderPicture(doc, paths) { id ->
                signalAlpha(id, "signal", level, alphaFg, alphaBg, alphaError)
            }
        }
        return true
    }

    fun generateStackedSignalPictures(
        svg: String,
        pictureCache: MutableMap<String, Picture>,
        alphaFg: Float,
        alphaBg: Float,
        alphaError: Float
    ): Boolean {
        if (!SimpleSvgParser.validateStackedSignalSvg(svg)) return false
        val (doc, paths) = compile(svg) ?: return false
        for (sim1 in -1..4) {
            for (sim2 in -1..4) {
                pictureCache["${sim1}_${sim2}"] = renderPicture(doc, paths) { id ->
                    signalAlpha(id, "signal_1", sim1, alphaFg, alphaBg, alphaError)
                        ?: signalAlpha(id, "signal_2", sim2, alphaFg, alphaBg, alphaError)
                }
            }
        }
        return true
    }

    fun generateWifiSignalPictures(
        svg: String,
        pictureCache: MutableMap<String, Picture>,
        alphaFg: Float,
        alphaBg: Float
    ): Int? {
        val segmentCount = SimpleSvgParser.parseWifiSignalSegmentCount(svg) ?: return null
        val (doc, paths) = compile(svg) ?: return null
        for (filledLevel in 0..segmentCount) {
            pictureCache[filledLevel.toString()] = renderPicture(doc, paths) { id ->
                if (!id.startsWith("wifi_")) return@renderPicture null
                val index = id.removePrefix("wifi_").toIntOrNull() ?: return@renderPicture null
                if (index <= filledLevel) alphaFg else alphaBg
            }
        }
        return segmentCount
    }

    private fun signalAlpha(
        id: String,
        prefix: String,
        level: Int,
        alphaFg: Float,
        alphaBg: Float,
        alphaError: Float
    ): Float? {
        val token = "${prefix}_"
        if (!id.startsWith(token)) return null
        val index = id.removePrefix(token).toIntOrNull() ?: return null
        if (index !in 1..4) return null
        return when {
            level == -1 -> alphaError
            index <= level -> alphaFg
            else -> alphaBg
        }
    }

    private fun buildAndroidPath(data: String, evenOdd: Boolean): Path {
        val path = Path()
        if (evenOdd) {
            path.fillType = Path.FillType.EVEN_ODD
        }
        var curX = 0f
        var curY = 0f
        var startX = 0f
        var startY = 0f
        var lastCtrlX = 0f
        var lastCtrlY = 0f
        var lastCmdType = '\u0000'

        for (cmd in SimpleSvgParser.parsePathData(data)) {
            when (cmd) {
                is PathCommand.MoveTo -> {
                    curX = if (cmd.relative) curX + cmd.x else cmd.x
                    curY = if (cmd.relative) curY + cmd.y else cmd.y
                    startX = curX
                    startY = curY
                    path.moveTo(curX, curY)
                    lastCmdType = 'M'
                }
                is PathCommand.LineTo -> {
                    curX = if (cmd.relative) curX + cmd.x else cmd.x
                    curY = if (cmd.relative) curY + cmd.y else cmd.y
                    path.lineTo(curX, curY)
                    lastCmdType = 'L'
                }
                is PathCommand.HorizontalLineTo -> {
                    curX = if (cmd.relative) curX + cmd.x else cmd.x
                    path.lineTo(curX, curY)
                    lastCmdType = 'H'
                }
                is PathCommand.VerticalLineTo -> {
                    curY = if (cmd.relative) curY + cmd.y else cmd.y
                    path.lineTo(curX, curY)
                    lastCmdType = 'V'
                }
                is PathCommand.CubicTo -> {
                    val x1 = if (cmd.relative) curX + cmd.x1 else cmd.x1
                    val y1 = if (cmd.relative) curY + cmd.y1 else cmd.y1
                    val x2 = if (cmd.relative) curX + cmd.x2 else cmd.x2
                    val y2 = if (cmd.relative) curY + cmd.y2 else cmd.y2
                    val x = if (cmd.relative) curX + cmd.x else cmd.x
                    val y = if (cmd.relative) curY + cmd.y else cmd.y
                    path.cubicTo(x1, y1, x2, y2, x, y)
                    lastCtrlX = x2
                    lastCtrlY = y2
                    curX = x
                    curY = y
                    lastCmdType = 'C'
                }
                is PathCommand.SmoothCubicTo -> {
                    val x1 = if (lastCmdType == 'C' || lastCmdType == 'S') 2f * curX - lastCtrlX else curX
                    val y1 = if (lastCmdType == 'C' || lastCmdType == 'S') 2f * curY - lastCtrlY else curY
                    val x2 = if (cmd.relative) curX + cmd.x2 else cmd.x2
                    val y2 = if (cmd.relative) curY + cmd.y2 else cmd.y2
                    val x = if (cmd.relative) curX + cmd.x else cmd.x
                    val y = if (cmd.relative) curY + cmd.y else cmd.y
                    path.cubicTo(x1, y1, x2, y2, x, y)
                    lastCtrlX = x2
                    lastCtrlY = y2
                    curX = x
                    curY = y
                    lastCmdType = 'S'
                }
                is PathCommand.QuadTo -> {
                    val x1 = if (cmd.relative) curX + cmd.x1 else cmd.x1
                    val y1 = if (cmd.relative) curY + cmd.y1 else cmd.y1
                    val x = if (cmd.relative) curX + cmd.x else cmd.x
                    val y = if (cmd.relative) curY + cmd.y else cmd.y
                    path.quadTo(x1, y1, x, y)
                    lastCtrlX = x1
                    lastCtrlY = y1
                    curX = x
                    curY = y
                    lastCmdType = 'Q'
                }
                is PathCommand.SmoothQuadTo -> {
                    val x1 = if (lastCmdType == 'Q' || lastCmdType == 'T') 2f * curX - lastCtrlX else curX
                    val y1 = if (lastCmdType == 'Q' || lastCmdType == 'T') 2f * curY - lastCtrlY else curY
                    val x = if (cmd.relative) curX + cmd.x else cmd.x
                    val y = if (cmd.relative) curY + cmd.y else cmd.y
                    path.quadTo(x1, y1, x, y)
                    lastCtrlX = x1
                    lastCtrlY = y1
                    curX = x
                    curY = y
                    lastCmdType = 'T'
                }
                PathCommand.Close -> {
                    path.close()
                    curX = startX
                    curY = startY
                    lastCmdType = 'Z'
                }
            }
        }
        return path
    }
}

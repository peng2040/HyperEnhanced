/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Adapted from XiaomiHelper StackedMobileIconUtils & SvgAnchorExtractor
 * Copyright (C) 2025 HowieHChen, howie.dev@outlook.com
 */
package dev.lackluster.mihelper.hook.rules.systemui.svg

import kotlin.math.ceil

/**
 * Pure-Kotlin SVG parser & validator for signal icon assets.
 * Zero Android dependencies so all geometry and level logic is JVM unit-testable.
 */
internal object SimpleSvgParser {
    data class NormalizedPoint(val x: Float, val y: Float)

    data class SvgPathElement(
        val id: String,
        val pathData: String,
        val evenOdd: Boolean
    )

    data class SvgRectElement(
        val id: String,
        val x: Float,
        val y: Float,
        val width: Float,
        val height: Float
    )

    data class SvgDocument(
        val viewBoxX: Float,
        val viewBoxY: Float,
        val viewBoxWidth: Float,
        val viewBoxHeight: Float,
        val paths: List<SvgPathElement>,
        val rects: List<SvgRectElement>
    )

    private val VIEW_BOX_REGEX = Regex("""viewBox\s*=\s*['"]([^'"]+)['"]""")
    private val WIDTH_REGEX = Regex("""<svg[^>]*\swidth\s*=\s*['"]([0-9.]+)(?:px)?['"]""")
    private val HEIGHT_REGEX = Regex("""<svg[^>]*\sheight\s*=\s*['"]([0-9.]+)(?:px)?['"]""")
    private val PATH_TAG_REGEX = Regex("""<path\b([^>]*)/>|<path\b([^>]*)>""")
    private val RECT_TAG_REGEX = Regex("""<rect\b([^>]*)/>|<rect\b([^>]*)>""")
    private val ATTR_REGEX = Regex("""([a-zA-Z_:][-a-zA-Z0-9_:.]*)\s*=\s*['"]([^'"]*)['"]""")
    private val WIFI_ID_REGEX = Regex("""id\s*=\s*['"](wifi_\d+)['"]""")

    private val REQUIRED_SINGLE_IDS = listOf("signal_1", "signal_2", "signal_3", "signal_4")
    private val REQUIRED_STACKED_IDS = listOf(
        "signal_1_1", "signal_1_2", "signal_1_3", "signal_1_4",
        "signal_2_1", "signal_2_2", "signal_2_3", "signal_2_4",
    )

    fun parse(svg: String): SvgDocument? {
        if (svg.isBlank()) return null
        val viewBox = VIEW_BOX_REGEX.find(svg)?.groupValues?.get(1)
            ?.trim()
            ?.split(Regex("""[\s,]+"""))
            ?.mapNotNull { it.toFloatOrNull() }
            ?.takeIf { it.size == 4 }
        val vbX = viewBox?.get(0) ?: 0f
        val vbY = viewBox?.get(1) ?: 0f
        val vbW = viewBox?.get(2) ?: WIDTH_REGEX.find(svg)?.groupValues?.get(1)?.toFloatOrNull() ?: return null
        val vbH = viewBox?.get(3) ?: HEIGHT_REGEX.find(svg)?.groupValues?.get(1)?.toFloatOrNull() ?: return null
        if (vbW <= 0f || vbH <= 0f) return null
        val aspect = vbW / vbH
        if (aspect > 16f || aspect < 1f / 16f) return null

        val paths = buildList {
            for (match in PATH_TAG_REGEX.findAll(svg)) {
                val attrsRaw = match.groupValues[1].ifEmpty { match.groupValues[2] }
                val attrs = parseAttrs(attrsRaw)
                val id = attrs["id"].orEmpty()
                val d = attrs["d"].orEmpty()
                if (d.isNotBlank()) {
                    add(SvgPathElement(id = id, pathData = d, evenOdd = attrs["fill-rule"] == "evenodd"))
                }
            }
        }
        val rects = buildList {
            for (match in RECT_TAG_REGEX.findAll(svg)) {
                val attrsRaw = match.groupValues[1].ifEmpty { match.groupValues[2] }
                val attrs = parseAttrs(attrsRaw)
                val id = attrs["id"].orEmpty()
                val x = attrs["x"]?.toFloatOrNull() ?: 0f
                val y = attrs["y"]?.toFloatOrNull() ?: 0f
                val w = attrs["width"]?.toFloatOrNull() ?: 0f
                val h = attrs["height"]?.toFloatOrNull() ?: 0f
                if (w > 0f && h > 0f) {
                    add(SvgRectElement(id = id, x = x, y = y, width = w, height = h))
                }
            }
        }
        if (paths.isEmpty()) return null
        return SvgDocument(vbX, vbY, vbW, vbH, paths, rects)
    }

    fun parseWifiSignalSegmentCount(svg: String): Int? {
        val ids = WIFI_ID_REGEX.findAll(svg).map { it.groupValues[1] }.toList()
        if (ids.size != ids.distinct().size) return null
        val numbers = ids.mapNotNull { it.removePrefix("wifi_").toIntOrNull() }
        if (numbers.isEmpty() || numbers.any { it !in 1..4 }) return null
        val count = numbers.max()
        return count.takeIf { numbers.toSet() == (1..count).toSet() }
    }

    fun remapWifiSignalLevel(rawLevel: Int, segmentCount: Int): Int {
        if (segmentCount !in 1..4) return 0
        return ceil(rawLevel.coerceIn(0, 4) * segmentCount / 4.0).toInt()
    }

    fun validateSingleSignalSvg(svg: String): Boolean =
        REQUIRED_SINGLE_IDS.all { id -> Regex("""id\s*=\s*['"]$id['"]""").containsMatchIn(svg) }

    fun validateStackedSignalSvg(svg: String): Boolean =
        REQUIRED_STACKED_IDS.all { id -> Regex("""id\s*=\s*['"]$id['"]""").containsMatchIn(svg) }

    fun extractTypeContainerCenterPercent(svg: String, id: String = "type_container"): NormalizedPoint? {
        val doc = parse(svg) ?: return null
        val rect = doc.rects.firstOrNull { it.id == id } ?: return null
        return NormalizedPoint(
            x = (rect.x + rect.width / 2f) / doc.viewBoxWidth,
            y = (rect.y + rect.height / 2f) / doc.viewBoxHeight
        )
    }

    sealed class PathCommand {
        data class MoveTo(val x: Float, val y: Float, val relative: Boolean) : PathCommand()
        data class LineTo(val x: Float, val y: Float, val relative: Boolean) : PathCommand()
        data class HorizontalLineTo(val x: Float, val relative: Boolean) : PathCommand()
        data class VerticalLineTo(val y: Float, val relative: Boolean) : PathCommand()
        data class CubicTo(
            val x1: Float, val y1: Float,
            val x2: Float, val y2: Float,
            val x: Float, val y: Float,
            val relative: Boolean
        ) : PathCommand()
        data class SmoothCubicTo(
            val x2: Float, val y2: Float,
            val x: Float, val y: Float,
            val relative: Boolean
        ) : PathCommand()
        data class QuadTo(
            val x1: Float, val y1: Float,
            val x: Float, val y: Float,
            val relative: Boolean
        ) : PathCommand()
        data class SmoothQuadTo(val x: Float, val y: Float, val relative: Boolean) : PathCommand()
        data object Close : PathCommand()
    }

    private val TOKEN_REGEX = Regex("""[a-zA-Z]|[-+]?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?""")

    fun parsePathData(d: String): List<PathCommand> {
        val tokens = TOKEN_REGEX.findAll(d).map { it.value }.toList()
        val commands = ArrayList<PathCommand>(tokens.size / 3 + 4)
        var i = 0
        var currentCmd = '\u0000'

        fun hasNumber(index: Int = i): Boolean = index < tokens.size && tokens[index].toFloatOrNull() != null
        fun hasNumbers(count: Int): Boolean {
            if (i + count > tokens.size) return false
            for (offset in 0 until count) {
                if (!hasNumber(i + offset)) return false
            }
            return true
        }
        fun nextFloat(): Float = tokens[i++].toFloat()

        while (i < tokens.size) {
            val token = tokens[i]
            if (token.length == 1 && token[0].isLetter()) {
                currentCmd = token[0]
                i++
            } else if (currentCmd == '\u0000') {
                break
            }

            when (currentCmd) {
                'M', 'm' -> {
                    val rel = currentCmd == 'm'
                    if (!hasNumbers(2)) {
                        while (hasNumber()) i++
                        continue
                    }
                    commands.add(PathCommand.MoveTo(nextFloat(), nextFloat(), rel))
                    currentCmd = if (rel) 'l' else 'L'
                }
                'L', 'l' -> {
                    val rel = currentCmd == 'l'
                    while (hasNumbers(2)) {
                        commands.add(PathCommand.LineTo(nextFloat(), nextFloat(), rel))
                    }
                    while (hasNumber()) i++
                }
                'H', 'h' -> {
                    val rel = currentCmd == 'h'
                    while (hasNumber()) {
                        commands.add(PathCommand.HorizontalLineTo(nextFloat(), rel))
                    }
                }
                'V', 'v' -> {
                    val rel = currentCmd == 'v'
                    while (hasNumber()) {
                        commands.add(PathCommand.VerticalLineTo(nextFloat(), rel))
                    }
                }
                'C', 'c' -> {
                    val rel = currentCmd == 'c'
                    while (hasNumbers(6)) {
                        commands.add(
                            PathCommand.CubicTo(
                                nextFloat(), nextFloat(),
                                nextFloat(), nextFloat(),
                                nextFloat(), nextFloat(),
                                rel
                            )
                        )
                    }
                    while (hasNumber()) i++
                }
                'S', 's' -> {
                    val rel = currentCmd == 's'
                    while (hasNumbers(4)) {
                        commands.add(
                            PathCommand.SmoothCubicTo(
                                nextFloat(), nextFloat(),
                                nextFloat(), nextFloat(),
                                rel
                            )
                        )
                    }
                    while (hasNumber()) i++
                }
                'Q', 'q' -> {
                    val rel = currentCmd == 'q'
                    while (hasNumbers(4)) {
                        commands.add(
                            PathCommand.QuadTo(
                                nextFloat(), nextFloat(),
                                nextFloat(), nextFloat(),
                                rel
                            )
                        )
                    }
                    while (hasNumber()) i++
                }
                'T', 't' -> {
                    val rel = currentCmd == 't'
                    while (hasNumbers(2)) {
                        commands.add(PathCommand.SmoothQuadTo(nextFloat(), nextFloat(), rel))
                    }
                    while (hasNumber()) i++
                }
                'Z', 'z' -> {
                    commands.add(PathCommand.Close)
                    currentCmd = '\u0000'
                }
                else -> {
                    // Unsupported SVG command (e.g. A/a); skip safely.
                    while (hasNumber()) i++
                }
            }
        }
        return commands
    }

    private fun parseAttrs(raw: String): Map<String, String> =
        ATTR_REGEX.findAll(raw).associate { it.groupValues[1] to it.groupValues[2] }
}

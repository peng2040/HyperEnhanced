package com.hyper.enhanced.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Cohesive minimalist line-art icon set (equal-width rounded strokes) for HyperEnhanced.
 */
object LineArtIcons {

    private val strokeBrush = SolidColor(Color.Black)

    val CalendarImport: ImageVector by lazy {
        ImageVector.Builder(
            name = "LineArtCalendarImport",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 6.5f)
                curveTo(4f, 5.12f, 5.12f, 4f, 6.5f, 4f)
                horizontalLineTo(17.5f)
                curveTo(18.88f, 4f, 20f, 5.12f, 20f, 6.5f)
                verticalLineTo(17.5f)
                curveTo(20f, 18.88f, 18.88f, 20f, 17.5f, 20f)
                horizontalLineTo(6.5f)
                curveTo(5.12f, 20f, 4f, 18.88f, 4f, 17.5f)
                close()
                moveTo(8f, 2.5f)
                verticalLineTo(5.5f)
                moveTo(16f, 2.5f)
                verticalLineTo(5.5f)
                moveTo(4f, 9f)
                horizontalLineTo(20f)
                moveTo(12f, 11.5f)
                verticalLineTo(17f)
                moveTo(9.5f, 14.5f)
                lineTo(12f, 17f)
                lineTo(14.5f, 14.5f)
            }
        }.build()
    }

    val ScheduleBell: ImageVector by lazy {
        ImageVector.Builder(
            name = "LineArtScheduleBell",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.5f, 10f)
                curveTo(6.5f, 6.96f, 8.96f, 4.5f, 12f, 4.5f)
                curveTo(15.04f, 4.5f, 17.5f, 6.96f, 17.5f, 10f)
                verticalLineTo(14.2f)
                lineTo(19f, 16.5f)
                horizontalLineTo(5f)
                lineTo(6.5f, 14.2f)
                close()
                moveTo(10f, 19f)
                curveTo(10.5f, 20.1f, 11.2f, 20.6f, 12f, 20.6f)
                curveTo(12.8f, 20.6f, 13.5f, 20.1f, 14f, 19f)
                moveTo(12f, 2.5f)
                verticalLineTo(4.2f)
            }
        }.build()
    }

    val SettingsSliders: ImageVector by lazy {
        ImageVector.Builder(
            name = "LineArtSettingsSliders",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 7f)
                horizontalLineTo(14f)
                moveTo(18f, 7f)
                horizontalLineTo(20f)
                moveTo(14f, 5f)
                verticalLineTo(9f)
                moveTo(4f, 12f)
                horizontalLineTo(8f)
                moveTo(12f, 12f)
                horizontalLineTo(20f)
                moveTo(8f, 10f)
                verticalLineTo(14f)
                moveTo(4f, 17f)
                horizontalLineTo(15f)
                moveTo(19f, 17f)
                horizontalLineTo(20f)
                moveTo(15f, 15f)
                verticalLineTo(19f)
            }
        }.build()
    }

    val XiaoAiSparkle: ImageVector by lazy {
        ImageVector.Builder(
            name = "LineArtXiaoAiSparkle",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3f)
                lineTo(14.4f, 9.6f)
                lineTo(21f, 12f)
                lineTo(14.4f, 14.4f)
                lineTo(12f, 21f)
                lineTo(9.6f, 14.4f)
                lineTo(3f, 12f)
                lineTo(9.6f, 9.6f)
                close()
            }
        }.build()
    }

    val ShieldRoot: ImageVector by lazy {
        ImageVector.Builder(
            name = "LineArtShieldRoot",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3f)
                lineTo(19f, 6f)
                verticalLineTo(11.5f)
                curveTo(19f, 16.1f, 15.9f, 19.6f, 12f, 21f)
                curveTo(8.1f, 19.6f, 5f, 16.1f, 5f, 11.5f)
                verticalLineTo(6f)
                close()
                moveTo(9.2f, 12.2f)
                lineTo(11.2f, 14.2f)
                lineTo(15f, 10.2f)
            }
        }.build()
    }
}

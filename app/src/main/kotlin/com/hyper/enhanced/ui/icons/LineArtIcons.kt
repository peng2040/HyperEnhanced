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

    val Refresh: ImageVector by lazy {
        ImageVector.Builder(
            name = "LineArtRefresh",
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
                moveTo(20f, 12f)
                arcTo(8f, 8f, 0f, isMoreThanHalf = false, isPositiveArc = true, 6.2f, 17.6f)
                moveTo(4f, 12f)
                arcTo(8f, 8f, 0f, isMoreThanHalf = false, isPositiveArc = true, 17.8f, 6.4f)
                moveTo(18.5f, 3.2f)
                lineTo(18.1f, 6.8f)
                lineTo(14.5f, 6.4f)
                moveTo(5.5f, 20.8f)
                lineTo(5.9f, 17.2f)
                lineTo(9.5f, 17.6f)
            }
        }.build()
    }

    val CheckCircle: ImageVector by lazy {
        ImageVector.Builder(
            name = "LineArtCheckCircle",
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
                moveTo(12f, 2.8f)
                arcTo(9.2f, 9.2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11.99f, 2.8f)
                moveTo(8.2f, 12.2f)
                lineTo(10.8f, 14.8f)
                lineTo(16f, 9.4f)
            }
        }.build()
    }

    val DeviceInfo: ImageVector by lazy {
        ImageVector.Builder(
            name = "LineArtDeviceInfo",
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
                moveTo(7.5f, 3.5f)
                horizontalLineTo(16.5f)
                curveTo(17.6f, 3.5f, 18.5f, 4.4f, 18.5f, 5.5f)
                verticalLineTo(18.5f)
                curveTo(18.5f, 19.6f, 17.6f, 20.5f, 16.5f, 20.5f)
                horizontalLineTo(7.5f)
                curveTo(6.4f, 20.5f, 5.5f, 19.6f, 5.5f, 18.5f)
                verticalLineTo(5.5f)
                curveTo(5.5f, 4.4f, 6.4f, 3.5f, 7.5f, 3.5f)
                close()
                moveTo(10.5f, 17.5f)
                horizontalLineTo(13.5f)
            }
        }.build()
    }

    val KeyPermission: ImageVector by lazy {
        ImageVector.Builder(
            name = "LineArtKeyPermission",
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
                moveTo(15f, 4.5f)
                arcTo(4.2f, 4.2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 14.99f, 4.5f)
                moveTo(12f, 11.6f)
                lineTo(5f, 18.6f)
                moveTo(6.5f, 17.1f)
                lineTo(8.8f, 19.4f)
                moveTo(9.2f, 14.4f)
                lineTo(11f, 16.2f)
            }
        }.build()
    }

    val TrashClear: ImageVector by lazy {
        ImageVector.Builder(
            name = "LineArtTrashClear",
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
                moveTo(4.5f, 7f)
                horizontalLineTo(19.5f)
                moveTo(9.5f, 4f)
                horizontalLineTo(14.5f)
                moveTo(7f, 7f)
                lineTo(7.8f, 18.5f)
                curveTo(7.9f, 19.6f, 8.8f, 20.5f, 9.9f, 20.5f)
                horizontalLineTo(14.1f)
                curveTo(15.2f, 20.5f, 16.1f, 19.6f, 16.2f, 18.5f)
                lineTo(17f, 7f)
                moveTo(10.5f, 11f)
                verticalLineTo(16.5f)
                moveTo(13.5f, 11f)
                verticalLineTo(16.5f)
            }
        }.build()
    }

    val ChevronRight: ImageVector by lazy {
        ImageVector.Builder(
            name = "LineArtChevronRight",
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
                moveTo(9.5f, 6.5f)
                lineTo(15f, 12f)
                lineTo(9.5f, 17.5f)
            }
        }.build()
    }

    val ArrowBack: ImageVector by lazy {
        ImageVector.Builder(
            name = "LineArtArrowBack",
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
                moveTo(19f, 12f)
                horizontalLineTo(5.5f)
                moveTo(11f, 6.5f)
                lineTo(5.5f, 12f)
                lineTo(11f, 17.5f)
            }
        }.build()
    }

    val Search: ImageVector by lazy {
        ImageVector.Builder(
            name = "LineArtSearch",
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
                moveTo(11f, 4.5f)
                arcTo(6.5f, 6.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 10.99f, 4.5f)
                moveTo(15.8f, 15.8f)
                lineTo(20f, 20f)
            }
        }.build()
    }

    val HomeModules: ImageVector by lazy {
        ImageVector.Builder(
            name = "LineArtHomeModules",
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
                moveTo(4.5f, 10.5f)
                lineTo(12f, 4.2f)
                lineTo(19.5f, 10.5f)
                verticalLineTo(18.5f)
                curveTo(19.5f, 19.3f, 18.8f, 20f, 18f, 20f)
                horizontalLineTo(6f)
                curveTo(5.2f, 20f, 4.5f, 19.3f, 4.5f, 18.5f)
                close()
                moveTo(9.5f, 20f)
                verticalLineTo(14f)
                horizontalLineTo(14.5f)
                verticalLineTo(20f)
            }
        }.build()
    }

    val ExportFile: ImageVector by lazy {
        ImageVector.Builder(
            name = "LineArtExportFile",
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
                moveTo(12f, 15.5f)
                verticalLineTo(5f)
                moveTo(8.5f, 8.5f)
                lineTo(12f, 5f)
                lineTo(15.5f, 8.5f)
                moveTo(4.5f, 15.5f)
                verticalLineTo(17.5f)
                curveTo(4.5f, 18.88f, 5.62f, 20f, 7f, 20f)
                horizontalLineTo(17f)
                curveTo(18.38f, 20f, 19.5f, 18.88f, 19.5f, 17.5f)
                verticalLineTo(15.5f)
            }
        }.build()
    }

    val LayersPreset: ImageVector by lazy {
        ImageVector.Builder(
            name = "LineArtLayersPreset",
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
                moveTo(12f, 4f)
                lineTo(20f, 8.2f)
                lineTo(12f, 12.4f)
                lineTo(4f, 8.2f)
                close()
                moveTo(4f, 12.2f)
                lineTo(12f, 16.4f)
                lineTo(20f, 12.2f)
                moveTo(4f, 16.2f)
                lineTo(12f, 20.4f)
                lineTo(20f, 16.2f)
            }
        }.build()
    }

    val InfoCircle: ImageVector by lazy {
        ImageVector.Builder(
            name = "LineArtInfoCircle",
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
                arcTo(9f, 9f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11.99f, 3f)
                moveTo(12f, 11f)
                verticalLineTo(16.2f)
                moveTo(12f, 7.8f)
                verticalLineTo(8.1f)
            }
        }.build()
    }
}

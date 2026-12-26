package com.nivak.player.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Sleek, Apple Music / SF-Symbol-inspired custom vector icons for player controls:
 * Lyrics, Queue, Sleep Timer, and Liked Heart.
 */
object NivakModernIcons {

    /** Rounded lyric quote-bubble with two clean uneven lyric lines inside. */
    val Lyrics: ImageVector by lazy {
        ImageVector.Builder(
            name = "ModernLyrics",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            // Rounded speech frame with soft bottom-left tail
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.5f, 4.2f)
                horizontalLineTo(17.5f)
                curveTo(19.4f, 4.2f, 20.8f, 5.6f, 20.8f, 7.5f)
                verticalLineTo(14.5f)
                curveTo(20.8f, 16.4f, 19.4f, 17.8f, 17.5f, 17.8f)
                horizontalLineTo(9.8f)
                lineTo(5.6f, 20.6f)
                curveTo(5.1f, 20.9f, 4.5f, 20.5f, 4.5f, 19.9f)
                verticalLineTo(17.5f)
                curveTo(3.7f, 16.8f, 3.2f, 15.7f, 3.2f, 14.5f)
                verticalLineTo(7.5f)
                curveTo(3.2f, 5.6f, 4.6f, 4.2f, 6.5f, 4.2f)
                close()
            }
            // Two crisp staggered lyric lines inside the bubble
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(7.5f, 9.2f)
                horizontalLineTo(16.5f)
                moveTo(7.5f, 13.0f)
                horizontalLineTo(13.2f)
            }
        }.build()
    }

    /** Sleek "Up Next / Playing Queue" bulleted stack icon. */
    val Queue: ImageVector by lazy {
        ImageVector.Builder(
            name = "ModernQueue",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            // Three crisp left bullet dots + sleek horizontal bars
            path(fill = SolidColor(Color.Black)) {
                // Top bullet dot (cx=4.5, cy=6.5, r=1.25)
                moveTo(5.75f, 6.5f)
                arcTo(1.25f, 1.25f, 0f, isMoreThanHalf = true, isPositiveArc = true, 3.25f, 6.5f)
                arcTo(1.25f, 1.25f, 0f, isMoreThanHalf = true, isPositiveArc = true, 5.75f, 6.5f)
                close()
                // Middle bullet dot (cx=4.5, cy=12.0, r=1.25)
                moveTo(5.75f, 12.0f)
                arcTo(1.25f, 1.25f, 0f, isMoreThanHalf = true, isPositiveArc = true, 3.25f, 12.0f)
                arcTo(1.25f, 1.25f, 0f, isMoreThanHalf = true, isPositiveArc = true, 5.75f, 12.0f)
                close()
                // Bottom bullet dot (cx=4.5, cy=17.5, r=1.25)
                moveTo(5.75f, 17.5f)
                arcTo(1.25f, 1.25f, 0f, isMoreThanHalf = true, isPositiveArc = true, 3.25f, 17.5f)
                arcTo(1.25f, 1.25f, 0f, isMoreThanHalf = true, isPositiveArc = true, 5.75f, 17.5f)
                close()
            }
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(8.8f, 6.5f)
                horizontalLineTo(20.5f)
                moveTo(8.8f, 12.0f)
                horizontalLineTo(20.5f)
                moveTo(8.8f, 17.5f)
                horizontalLineTo(17.5f)
            }
        }.build()
    }

    /** Delicate crescent moon with micro-sparkle stars for Sleep Timer. */
    val SleepTimer: ImageVector by lazy {
        ImageVector.Builder(
            name = "ModernSleepTimer",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(20.2f, 14.3f)
                curveTo(19.0f, 14.8f, 17.6f, 15.1f, 16.2f, 15.1f)
                curveTo(11.3f, 15.1f, 7.4f, 11.2f, 7.4f, 6.3f)
                curveTo(7.4f, 5.1f, 7.7f, 4.0f, 8.1f, 3.0f)
                curveTo(5.0f, 4.1f, 2.8f, 7.1f, 2.8f, 10.6f)
                curveTo(2.8f, 15.1f, 6.4f, 18.8f, 11.0f, 18.8f)
                curveTo(15.0f, 18.8f, 18.3f, 16.5f, 20.2f, 14.3f)
                close()
            }
            // Minimal sparkle dot top-right
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.65f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(16.5f, 5.5f)
                verticalLineTo(8.5f)
                moveTo(15.0f, 7.0f)
                horizontalLineTo(18.0f)
            }
        }.build()
    }

    /** Sleek symmetrical outlined heart. */
    val HeartOutline: ImageVector by lazy {
        ImageVector.Builder(
            name = "ModernHeartOutline",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12.0f, 20.2f)
                curveTo(12.0f, 20.2f, 3.8f, 14.9f, 3.8f, 9.1f)
                curveTo(3.8f, 6.2f, 6.1f, 4.2f, 8.6f, 4.2f)
                curveTo(10.2f, 4.2f, 11.4f, 5.0f, 12.0f, 6.1f)
                curveTo(12.6f, 5.0f, 13.8f, 4.2f, 15.4f, 4.2f)
                curveTo(17.9f, 4.2f, 20.2f, 6.2f, 20.2f, 9.1f)
                curveTo(20.2f, 14.9f, 12.0f, 20.2f, 12.0f, 20.2f)
                close()
            }
        }.build()
    }

    /** Sleek symmetrical filled heart matching [HeartOutline]. */
    val HeartFilled: ImageVector by lazy {
        ImageVector.Builder(
            name = "ModernHeartFilled",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12.0f, 20.8f)
                curveTo(11.7f, 20.8f, 11.4f, 20.7f, 11.2f, 20.5f)
                curveTo(9.8f, 19.6f, 3.0f, 14.8f, 3.0f, 9.1f)
                curveTo(3.0f, 5.8f, 5.6f, 3.4f, 8.6f, 3.4f)
                curveTo(10.2f, 3.4f, 11.5f, 4.1f, 12.0f, 4.8f)
                curveTo(12.5f, 4.1f, 13.8f, 3.4f, 15.4f, 3.4f)
                curveTo(18.4f, 3.4f, 21.0f, 5.8f, 21.0f, 9.1f)
                curveTo(21.0f, 14.8f, 14.2f, 19.6f, 12.8f, 20.5f)
                curveTo(12.6f, 20.7f, 12.3f, 20.8f, 12.0f, 20.8f)
                close()
            }
        }.build()
    }

    /** AirPlay / Audio Output broadcast wave icon. */
    val AudioOutput: ImageVector by lazy {
        ImageVector.Builder(
            name = "ModernAudioOutput",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4.9f, 16.4f)
                arcTo(9.0f, 9.0f, 0f, isMoreThanHalf = true, isPositiveArc = true, 19.1f, 16.4f)
            }
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(7.8f, 14.3f)
                arcTo(5.2f, 5.2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 16.2f, 14.3f)
            }
            path(
                fill = SolidColor(Color.Black),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.2f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12.0f, 13.6f)
                lineTo(16.2f, 19.4f)
                horizontalLineTo(7.8f)
                close()
            }
        }.build()
    }

    /** Bold sculpted previous-track double arrow icon. */
    val TransportPrev: ImageVector by lazy {
        ImageVector.Builder(
            name = "ModernTransportPrev",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.6f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3.6f, 12.0f)
                lineTo(11.4f, 6.8f)
                verticalLineTo(17.2f)
                close()
                moveTo(11.4f, 12.0f)
                lineTo(19.2f, 6.8f)
                verticalLineTo(17.2f)
                close()
            }
        }.build()
    }

    /** Bold sculpted next-track double arrow icon. */
    val TransportNext: ImageVector by lazy {
        ImageVector.Builder(
            name = "ModernTransportNext",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.6f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12.6f, 12.0f)
                lineTo(4.8f, 6.8f)
                verticalLineTo(17.2f)
                close()
                moveTo(20.4f, 12.0f)
                lineTo(12.6f, 6.8f)
                verticalLineTo(17.2f)
                close()
            }
        }.build()
    }
}

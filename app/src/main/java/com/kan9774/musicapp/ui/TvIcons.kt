package com.kan9774.musicapp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.sin

enum class TvIcon {
    HOME,
    LIBRARY,
    SETTINGS,
    PLAY,
    PAUSE,
    NEXT,
    PREVIOUS,
    SHUFFLE,
    REPEAT,
    BACK,
    MUSIC,
    SEARCH,
    CLOSE,
    MORE,
    QUEUE,
    PLUS,
    UP,
    DOWN,
    TRASH,
    HEART,
    HEART_FILLED,
    SHARE,
    DRAG,
    PLAYLIST_ADD
}

/** Íconos vectoriales mínimos dibujados con Canvas, sin dependencias extra. */
@Composable
fun TvIconView(icon: TvIcon, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        drawIcon(icon, tint)
    }
}

private fun DrawScope.drawIcon(icon: TvIcon, tint: Color) {
    val w = size.width
    val h = size.height
    val s = minOf(w, h)
    val stroke = s * 0.085f
    val line = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun pt(x: Float, y: Float) = Offset(x * w, y * h)

    when (icon) {
        TvIcon.HOME -> {
            val roof = Path().apply {
                moveTo(0.12f * w, 0.48f * h)
                lineTo(0.5f * w, 0.14f * h)
                lineTo(0.88f * w, 0.48f * h)
            }
            drawPath(roof, tint, style = line)
            val body = Path().apply {
                moveTo(0.22f * w, 0.44f * h)
                lineTo(0.22f * w, 0.86f * h)
                lineTo(0.42f * w, 0.86f * h)
                lineTo(0.42f * w, 0.62f * h)
                lineTo(0.58f * w, 0.62f * h)
                lineTo(0.58f * w, 0.86f * h)
                lineTo(0.78f * w, 0.86f * h)
                lineTo(0.78f * w, 0.44f * h)
            }
            drawPath(body, tint, style = line)
        }

        TvIcon.LIBRARY -> {
            drawLine(tint, pt(0.26f, 0.2f), pt(0.26f, 0.86f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.5f, 0.32f), pt(0.5f, 0.86f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.72f, 0.16f), pt(0.8f, 0.84f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.18f, 0.86f), pt(0.86f, 0.86f), stroke, StrokeCap.Round)
        }

        TvIcon.SETTINGS -> {
            drawCircle(tint, radius = s * 0.2f, center = Offset(w / 2, h / 2), style = line)
            for (i in 0 until 8) {
                val angle = Math.toRadians((i * 45).toDouble())
                val c = cos(angle).toFloat()
                val sn = sin(angle).toFloat()
                drawLine(
                    tint,
                    Offset(w / 2 + c * s * 0.32f, h / 2 + sn * s * 0.32f),
                    Offset(w / 2 + c * s * 0.44f, h / 2 + sn * s * 0.44f),
                    stroke,
                    StrokeCap.Round
                )
            }
        }

        TvIcon.PLAY -> {
            val path = Path().apply {
                moveTo(0.3f * w, 0.17f * h)
                lineTo(0.84f * w, 0.5f * h)
                lineTo(0.3f * w, 0.83f * h)
                close()
            }
            drawPath(path, tint)
        }

        TvIcon.PAUSE -> {
            drawRoundRect(
                tint,
                topLeft = pt(0.24f, 0.17f),
                size = Size(0.19f * w, 0.66f * h),
                cornerRadius = CornerRadius(s * 0.04f, s * 0.04f)
            )
            drawRoundRect(
                tint,
                topLeft = pt(0.57f, 0.17f),
                size = Size(0.19f * w, 0.66f * h),
                cornerRadius = CornerRadius(s * 0.04f, s * 0.04f)
            )
        }

        TvIcon.NEXT -> {
            val path = Path().apply {
                moveTo(0.22f * w, 0.19f * h)
                lineTo(0.7f * w, 0.5f * h)
                lineTo(0.22f * w, 0.81f * h)
                close()
            }
            drawPath(path, tint)
            drawLine(tint, pt(0.8f, 0.2f), pt(0.8f, 0.8f), stroke, StrokeCap.Round)
        }

        TvIcon.PREVIOUS -> {
            val path = Path().apply {
                moveTo(0.78f * w, 0.19f * h)
                lineTo(0.3f * w, 0.5f * h)
                lineTo(0.78f * w, 0.81f * h)
                close()
            }
            drawPath(path, tint)
            drawLine(tint, pt(0.2f, 0.2f), pt(0.2f, 0.8f), stroke, StrokeCap.Round)
        }

        TvIcon.SHUFFLE -> {
            val upper = Path().apply {
                moveTo(0.14f * w, 0.3f * h)
                lineTo(0.34f * w, 0.3f * h)
                lineTo(0.66f * w, 0.7f * h)
                lineTo(0.86f * w, 0.7f * h)
            }
            val lower = Path().apply {
                moveTo(0.14f * w, 0.7f * h)
                lineTo(0.34f * w, 0.7f * h)
                lineTo(0.66f * w, 0.3f * h)
                lineTo(0.86f * w, 0.3f * h)
            }
            drawPath(upper, tint, style = line)
            drawPath(lower, tint, style = line)
            val arrow = Path().apply {
                moveTo(0.72f * w, 0.16f * h)
                lineTo(0.88f * w, 0.3f * h)
                lineTo(0.72f * w, 0.44f * h)
            }
            drawPath(arrow, tint, style = line)
            val arrow2 = Path().apply {
                moveTo(0.72f * w, 0.56f * h)
                lineTo(0.88f * w, 0.7f * h)
                lineTo(0.72f * w, 0.84f * h)
            }
            drawPath(arrow2, tint, style = line)
        }

        TvIcon.REPEAT -> {
            val top = Path().apply {
                moveTo(0.22f * w, 0.36f * h)
                lineTo(0.74f * w, 0.36f * h)
            }
            val bottom = Path().apply {
                moveTo(0.78f * w, 0.64f * h)
                lineTo(0.26f * w, 0.64f * h)
            }
            drawPath(top, tint, style = line)
            drawPath(bottom, tint, style = line)
            drawLine(tint, pt(0.22f, 0.36f), pt(0.22f, 0.2f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.22f, 0.36f), pt(0.38f, 0.36f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.78f, 0.64f), pt(0.78f, 0.8f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.78f, 0.64f), pt(0.62f, 0.64f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.3f, 0.24f), pt(0.74f, 0.24f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.3f, 0.76f), pt(0.74f, 0.76f), stroke, StrokeCap.Round)
        }

        TvIcon.BACK -> {
            val path = Path().apply {
                moveTo(0.22f * w, 0.5f * h)
                lineTo(0.82f * w, 0.5f * h)
            }
            drawPath(path, tint, style = line)
            val arrow = Path().apply {
                moveTo(0.46f * w, 0.22f * h)
                lineTo(0.18f * w, 0.5f * h)
                lineTo(0.46f * w, 0.78f * h)
            }
            drawPath(arrow, tint, style = line)
        }

        TvIcon.MUSIC -> {
            drawLine(tint, pt(0.38f, 0.72f), pt(0.38f, 0.2f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.74f, 0.64f), pt(0.74f, 0.14f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.38f, 0.2f), pt(0.74f, 0.14f), stroke, StrokeCap.Round)
            drawCircle(tint, radius = s * 0.13f, center = pt(0.27f, 0.74f), style = line)
            drawCircle(tint, radius = s * 0.13f, center = pt(0.63f, 0.66f), style = line)
        }

        TvIcon.SEARCH -> {
            drawCircle(tint, radius = s * 0.26f, center = pt(0.43f, 0.43f), style = line)
            drawLine(tint, pt(0.62f, 0.62f), pt(0.86f, 0.86f), stroke, StrokeCap.Round)
        }

        TvIcon.CLOSE -> {
            drawLine(tint, pt(0.24f, 0.24f), pt(0.76f, 0.76f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.76f, 0.24f), pt(0.24f, 0.76f), stroke, StrokeCap.Round)
        }

        TvIcon.MORE -> {
            drawCircle(tint, radius = s * 0.075f, center = pt(0.22f, 0.5f))
            drawCircle(tint, radius = s * 0.075f, center = pt(0.5f, 0.5f))
            drawCircle(tint, radius = s * 0.075f, center = pt(0.78f, 0.5f))
        }

        TvIcon.QUEUE -> {
            drawLine(tint, pt(0.16f, 0.28f), pt(0.84f, 0.28f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.16f, 0.5f), pt(0.84f, 0.5f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.16f, 0.72f), pt(0.62f, 0.72f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.76f, 0.64f), pt(0.76f, 0.84f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.66f, 0.74f), pt(0.86f, 0.74f), stroke, StrokeCap.Round)
        }

        TvIcon.PLUS -> {
            drawLine(tint, pt(0.5f, 0.2f), pt(0.5f, 0.8f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.2f, 0.5f), pt(0.8f, 0.5f), stroke, StrokeCap.Round)
        }

        TvIcon.UP -> {
            val path = Path().apply {
                moveTo(0.2f * w, 0.62f * h)
                lineTo(0.5f * w, 0.3f * h)
                lineTo(0.8f * w, 0.62f * h)
            }
            drawPath(path, tint, style = line)
        }

        TvIcon.DOWN -> {
            val path = Path().apply {
                moveTo(0.2f * w, 0.38f * h)
                lineTo(0.5f * w, 0.7f * h)
                lineTo(0.8f * w, 0.38f * h)
            }
            drawPath(path, tint, style = line)
        }

        TvIcon.TRASH -> {
            drawLine(tint, pt(0.2f, 0.3f), pt(0.8f, 0.3f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.4f, 0.2f), pt(0.6f, 0.2f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.28f, 0.3f), pt(0.32f, 0.84f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.72f, 0.3f), pt(0.68f, 0.84f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.32f, 0.84f), pt(0.68f, 0.84f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.44f, 0.42f), pt(0.44f, 0.72f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.56f, 0.42f), pt(0.56f, 0.72f), stroke, StrokeCap.Round)
        }

        TvIcon.HEART, TvIcon.HEART_FILLED -> {
            val heart = Path().apply {
                moveTo(0.5f * w, 0.84f * h)
                cubicTo(0.16f * w, 0.62f * h, 0.12f * w, 0.40f * h, 0.22f * w, 0.28f * h)
                cubicTo(0.30f * w, 0.18f * h, 0.44f * w, 0.20f * h, 0.5f * w, 0.33f * h)
                cubicTo(0.56f * w, 0.20f * h, 0.70f * w, 0.18f * h, 0.78f * w, 0.28f * h)
                cubicTo(0.88f * w, 0.40f * h, 0.84f * w, 0.62f * h, 0.5f * w, 0.84f * h)
                close()
            }
            if (icon == TvIcon.HEART_FILLED) {
                drawPath(heart, tint)
            } else {
                drawPath(heart, tint, style = line)
            }
        }

        // Ícono estándar de Android para compartir (tres nodos conectados).
        TvIcon.SHARE -> {
            val dot = s * 0.095f
            val left = pt(0.25f, 0.5f)
            val topRight = pt(0.75f, 0.22f)
            val bottomRight = pt(0.75f, 0.78f)
            drawLine(tint, left, topRight, stroke * 0.9f, StrokeCap.Round)
            drawLine(tint, left, bottomRight, stroke * 0.9f, StrokeCap.Round)
            drawCircle(tint, radius = dot, center = left)
            drawCircle(tint, radius = dot, center = topRight)
            drawCircle(tint, radius = dot, center = bottomRight)
        }

        // Asa de tres rayitas para arrastrar y reordenar.
        TvIcon.DRAG -> {
            drawLine(tint, pt(0.18f, 0.28f), pt(0.82f, 0.28f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.18f, 0.5f), pt(0.82f, 0.5f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.18f, 0.72f), pt(0.82f, 0.72f), stroke, StrokeCap.Round)
        }

        // Lista con signo más: agregar a playlist.
        TvIcon.PLAYLIST_ADD -> {
            drawLine(tint, pt(0.16f, 0.28f), pt(0.62f, 0.28f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.16f, 0.5f), pt(0.62f, 0.5f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.16f, 0.72f), pt(0.46f, 0.72f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.76f, 0.56f), pt(0.76f, 0.88f), stroke, StrokeCap.Round)
            drawLine(tint, pt(0.6f, 0.72f), pt(0.92f, 0.72f), stroke, StrokeCap.Round)
        }
    }
}

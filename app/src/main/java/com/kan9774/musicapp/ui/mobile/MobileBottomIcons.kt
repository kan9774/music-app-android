package com.kan9774.musicapp.ui.mobile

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

/**
 * Íconos de la barra inferior de celular: mismo tamaño y trazo; contorno cuando
 * la pestaña está inactiva y relleno blanco cuando está activa.
 */
@Composable
fun MobileTabIcon(
    tab: MobileTab,
    selected: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        drawTabIcon(tab, selected, tint)
    }
}

private fun DrawScope.drawTabIcon(tab: MobileTab, selected: Boolean, tint: Color) {
    val w = size.width
    val h = size.height
    val s = minOf(w, h)
    val strokeWidth = s * 0.085f
    val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun pt(x: Float, y: Float) = Offset(x * w, y * h)

    fun drawShape(path: Path) {
        if (selected) {
            drawPath(path, tint)
        } else {
            drawPath(path, tint, style = stroke)
        }
    }

    when (tab) {
        MobileTab.HOME -> {
            val house = Path().apply {
                moveTo(0.5f * w, 0.13f * h)
                lineTo(0.88f * w, 0.45f * h)
                lineTo(0.80f * w, 0.45f * h)
                lineTo(0.80f * w, 0.86f * h)
                lineTo(0.59f * w, 0.86f * h)
                lineTo(0.59f * w, 0.62f * h)
                lineTo(0.41f * w, 0.62f * h)
                lineTo(0.41f * w, 0.86f * h)
                lineTo(0.20f * w, 0.86f * h)
                lineTo(0.20f * w, 0.45f * h)
                lineTo(0.12f * w, 0.45f * h)
                close()
            }
            drawShape(house)
        }

        MobileTab.SEARCH -> {
            val center = pt(0.42f, 0.42f)
            val radius = s * 0.25f
            if (selected) {
                drawCircle(tint, radius = radius, center = center)
            } else {
                drawCircle(tint, radius = radius, center = center, style = stroke)
            }
            drawLine(
                tint,
                pt(0.61f, 0.61f),
                pt(0.86f, 0.86f),
                strokeWidth,
                StrokeCap.Round
            )
        }

        MobileTab.LIBRARY -> {
            // Tres líneas verticales tipo lomo de libros; la última va inclinada.
            val barWidth = 0.13f
            fun verticalBar(left: Float) = Path().apply {
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        left = left * w,
                        top = 0.18f * h,
                        right = (left + barWidth) * w,
                        bottom = 0.84f * h,
                        cornerRadius = CornerRadius(strokeWidth * 0.35f, strokeWidth * 0.35f)
                    )
                )
            }
            val slanted = Path().apply {
                moveTo(0.72f * w, 0.18f * h)
                lineTo(0.85f * w, 0.18f * h)
                lineTo(0.93f * w, 0.84f * h)
                lineTo(0.80f * w, 0.84f * h)
                close()
            }
            drawShape(verticalBar(0.17f))
            drawShape(verticalBar(0.42f))
            drawShape(slanted)
        }

        MobileTab.CREATE -> {
            val plus = Path().apply {
                moveTo(0.42f * w, 0.14f * h)
                lineTo(0.58f * w, 0.14f * h)
                lineTo(0.58f * w, 0.42f * h)
                lineTo(0.86f * w, 0.42f * h)
                lineTo(0.86f * w, 0.58f * h)
                lineTo(0.58f * w, 0.58f * h)
                lineTo(0.58f * w, 0.86f * h)
                lineTo(0.42f * w, 0.86f * h)
                lineTo(0.42f * w, 0.58f * h)
                lineTo(0.14f * w, 0.58f * h)
                lineTo(0.14f * w, 0.42f * h)
                lineTo(0.42f * w, 0.42f * h)
                close()
            }
            drawShape(plus)
        }
    }
}

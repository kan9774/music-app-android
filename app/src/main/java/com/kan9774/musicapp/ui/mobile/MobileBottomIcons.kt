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
import androidx.compose.ui.unit.dp

/**
 * Iconos de la barra inferior de celular: mismos dibujos y etiquetas, trazo 1.25,
 * sin relleno. El estado activo/inactivo solo cambia el color (blanco/gris).
 */
@Composable
fun MobileTabIcon(
    tab: MobileTab,
    selected: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        drawTabIcon(tab, tint)
    }
}

private fun DrawScope.drawTabIcon(tab: MobileTab, tint: Color) {
    val u = minOf(size.width, size.height) / MOBILE_ICON_GRID
    val stroke = Stroke(
        width = MOBILE_ICON_STROKE.dp.toPx(),
        cap = StrokeCap.Round,
        join = StrokeJoin.Round
    )
    fun p(x: Float, y: Float) = Offset(x * u, y * u)

    when (tab) {
        MobileTab.HOME -> {
            val house = Path().apply {
                moveTo(12f * u, 3f * u)
                lineTo(21f * u, 11f * u)
                lineTo(19.2f * u, 11f * u)
                lineTo(19.2f * u, 21f * u)
                lineTo(14f * u, 21f * u)
                lineTo(14f * u, 15f * u)
                lineTo(10f * u, 15f * u)
                lineTo(10f * u, 21f * u)
                lineTo(4.8f * u, 21f * u)
                lineTo(4.8f * u, 11f * u)
                lineTo(3f * u, 11f * u)
                close()
            }
            drawPath(house, tint, style = stroke)
        }

        MobileTab.SEARCH -> {
            drawCircle(tint, radius = 6f * u, center = p(10f, 10f), style = stroke)
            drawLine(tint, p(14.6f, 14.6f), p(20.6f, 20.6f), stroke.width, StrokeCap.Round)
        }

        MobileTab.LIBRARY -> {
            // Tres lomos de libro; el último va inclinado.
            fun verticalBar(left: Float) {
                drawRoundRect(
                    color = tint,
                    topLeft = p(left, 4.3f),
                    size = Size(3.1f * u, 16f * u),
                    cornerRadius = CornerRadius(0.5f * u, 0.5f * u),
                    style = stroke
                )
            }
            val slanted = Path().apply {
                moveTo(17.3f * u, 4.3f * u)
                lineTo(20.4f * u, 4.3f * u)
                lineTo(22.3f * u, 20.3f * u)
                lineTo(19.2f * u, 20.3f * u)
                close()
            }
            verticalBar(4.1f)
            verticalBar(10.1f)
            drawPath(slanted, tint, style = stroke)
        }

        MobileTab.CREATE -> {
            val plus = Path().apply {
                moveTo(10.1f * u, 3.4f * u)
                lineTo(13.9f * u, 3.4f * u)
                lineTo(13.9f * u, 10.1f * u)
                lineTo(20.6f * u, 10.1f * u)
                lineTo(20.6f * u, 13.9f * u)
                lineTo(13.9f * u, 13.9f * u)
                lineTo(13.9f * u, 20.6f * u)
                lineTo(10.1f * u, 20.6f * u)
                lineTo(10.1f * u, 13.9f * u)
                lineTo(3.4f * u, 13.9f * u)
                lineTo(3.4f * u, 10.1f * u)
                lineTo(10.1f * u, 10.1f * u)
                close()
            }
            drawPath(plus, tint, style = stroke)
        }
    }
}

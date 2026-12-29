package com.kan9774.musicapp.ui.mobile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Grilla y trazo comunes de los iconos vectoriales propios del celular. */
const val MOBILE_ICON_GRID = 24f
const val MOBILE_ICON_STROKE = 1.25f

enum class MobileIcon {
    ADD_TRACK,
    EDIT,
    SHARE,
    DELETE,
    QUEUE_PLAY
}

/** Dibuja un icono propio sobre una grilla de 24 x 24 con trazo de 1.25dp y puntas redondeadas. */
@Composable
fun MobileIconView(
    icon: MobileIcon,
    tint: Color,
    modifier: Modifier = Modifier.size(24.dp)
) {
    Canvas(modifier = modifier) {
        drawMobileIcon(icon, tint)
    }
}

private fun DrawScope.drawMobileIcon(icon: MobileIcon, tint: Color) {
    val u = minOf(size.width, size.height) / MOBILE_ICON_GRID
    val stroke = Stroke(
        width = MOBILE_ICON_STROKE.dp.toPx(),
        cap = StrokeCap.Round,
        join = StrokeJoin.Round
    )
    fun p(x: Float, y: Float) = Offset(x * u, y * u)
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
        drawLine(tint, p(x1, y1), p(x2, y2), stroke.width, StrokeCap.Round)
    }
    fun path(block: Path.() -> Unit): Path = Path().apply(block)
    fun drawPath(path: Path) = drawPath(path, tint, style = stroke)
    fun roundedSquare(left: Float, top: Float, right: Float, bottom: Float, radius: Float) {
        drawRoundRect(
            color = tint,
            topLeft = p(left, top),
            size = Size((right - left) * u, (bottom - top) * u),
            cornerRadius = CornerRadius(radius * u, radius * u),
            style = stroke
        )
    }

    when (icon) {
        MobileIcon.ADD_TRACK -> {
            // Dos cuadrados iguales: contorno detrás y cuadrado con "+" delante.
            roundedSquare(7f, 3f, 21f, 17f, 3f)
            roundedSquare(3f, 7f, 17f, 21f, 3f)
            line(10f, 11f, 10f, 17f)
            line(7f, 14f, 13f, 14f)
        }

        MobileIcon.EDIT -> {
            roundedSquare(5f, 5f, 19f, 19f, 3.5f)
            // Lápiz inclinado con la punta abajo a la izquierda.
            val pencil = path {
                moveTo(8.0f * u, 16.2f * u)
                lineTo(9.2f * u, 13.8f * u)
                lineTo(15.2f * u, 7.8f * u)
                lineTo(16.8f * u, 9.4f * u)
                lineTo(10.8f * u, 15.4f * u)
                close()
            }
            drawPath(pencil)
            line(14.4f, 8.6f, 16.0f, 10.2f)
        }

        MobileIcon.SHARE -> {
            // Cuadrado abierto por arriba y flecha hacia arriba.
            drawPath(
                path {
                    moveTo(8f * u, 6f * u)
                    lineTo(6.5f * u, 6f * u)
                    quadraticTo(5f * u, 6f * u, 5f * u, 7.5f * u)
                    lineTo(5f * u, 17.5f * u)
                    quadraticTo(5f * u, 19f * u, 6.5f * u, 19f * u)
                    lineTo(17.5f * u, 19f * u)
                    quadraticTo(19f * u, 19f * u, 19f * u, 17.5f * u)
                    lineTo(19f * u, 7.5f * u)
                    quadraticTo(19f * u, 6f * u, 17.5f * u, 6f * u)
                    lineTo(16f * u, 6f * u)
                },
                tint,
                style = stroke
            )
            line(12f, 15.5f, 12f, 3.5f)
            drawPath(
                path {
                    moveTo(8.5f * u, 7f * u)
                    lineTo(12f * u, 3.5f * u)
                    lineTo(15.5f * u, 7f * u)
                },
                tint,
                style = stroke
            )
        }

        MobileIcon.DELETE -> {
            roundedSquare(5f, 5f, 19f, 19f, 3.5f)
            // Tacho de basura dentro del cuadrado.
            line(8f, 8.5f, 16f, 8.5f)
            drawPath(
                path {
                    moveTo(10.5f * u, 8.5f * u)
                    lineTo(10.5f * u, 7f * u)
                    lineTo(13.5f * u, 7f * u)
                    lineTo(13.5f * u, 8.5f * u)
                },
                tint,
                style = stroke
            )
            drawPath(
                path {
                    moveTo(9.4f * u, 8.5f * u)
                    lineTo(10.2f * u, 17f * u)
                    lineTo(13.8f * u, 17f * u)
                    lineTo(14.6f * u, 8.5f * u)
                },
                tint,
                style = stroke
            )
            line(11.4f, 11f, 11.4f, 14.8f)
            line(12.6f, 11f, 12.6f, 14.8f)
        }

        MobileIcon.QUEUE_PLAY -> {
            // Play con una línea al lado y tres líneas completas debajo.
            drawPath(
                path {
                    moveTo(3.5f * u, 3.5f * u)
                    lineTo(9.5f * u, 7.5f * u)
                    lineTo(3.5f * u, 11.5f * u)
                    close()
                },
                tint,
                style = stroke
            )
            line(12f, 7.5f, 20.5f, 7.5f)
            line(3.5f, 14.2f, 20.5f, 14.2f)
            line(3.5f, 17.4f, 20.5f, 17.4f)
            line(3.5f, 20.6f, 20.5f, 20.6f)
        }
    }
}

/** Botón de icono sin texto con área táctil de 48dp y descripción accesible. */
@Composable
fun MobileActionIconButton(
    icon: MobileIcon,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MobileText,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        MobileIconView(
            icon = icon,
            tint = if (enabled) tint else tint.copy(alpha = 0.35f),
            modifier = Modifier.size(24.dp)
        )
    }
}

/** Fila horizontal de acciones de la playlist, solo iconos. */
@Composable
fun MobilePlaylistActionsRow(
    sharedReadonly: Boolean,
    onAddTrack: () -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier) {
        MobileActionIconButton(
            icon = MobileIcon.ADD_TRACK,
            contentDescription = "Agregar tema",
            onClick = onAddTrack
        )
        MobileActionIconButton(
            icon = MobileIcon.EDIT,
            contentDescription = "Editar",
            onClick = onEdit
        )
        MobileActionIconButton(
            icon = MobileIcon.SHARE,
            contentDescription = if (sharedReadonly) "Dejar de compartir" else "Compartir",
            onClick = onShare
        )
        MobileActionIconButton(
            icon = MobileIcon.DELETE,
            contentDescription = "Eliminar playlist",
            onClick = onDelete
        )
    }
}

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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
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
    QUEUE_PLAY,
    HOME,
    FIND,
    LIB,
    NEW,
    SETTINGS
}

private const val ROUND_RECT_18 = "M7 3H17A4 4 0 0 1 21 7V17A4 4 0 0 1 17 21H7A4 4 0 0 1 3 17V7A4 4 0 0 1 7 3Z"

// Datos SVG exactos (viewBox 0 0 24 24); los rect son paths con su radio.
private val MOBILE_ICON_PATH_DATA: Map<MobileIcon, List<String>> = mapOf(
    MobileIcon.ADD_TRACK to listOf(
        "M8 3h10a3 3 0 0 1 3 3v10",
        "M6.5 6H14.5A3.5 3.5 0 0 1 18 9.5V17.5A3.5 3.5 0 0 1 14.5 21H6.5A3.5 3.5 0 0 1 3 17.5V9.5A3.5 3.5 0 0 1 6.5 6Z",
        "M10.5 10v7M7 13.5h7"
    ),
    MobileIcon.EDIT to listOf(
        ROUND_RECT_18,
        "M7.5 16.5l.6-3 6.4-6.4a1.7 1.7 0 0 1 2.4 2.4l-6.4 6.4z"
    ),
    MobileIcon.DELETE to listOf(
        ROUND_RECT_18,
        "M7.5 8.5h9M10 8.5V7h4v1.5M8.7 8.5l.6 8.5h5.4l.6-8.5M11 11v3.5M13 11v3.5"
    ),
    MobileIcon.SHARE to listOf(
        "M8 8H6.5a3.5 3.5 0 0 0-3.5 3.5v6A3.5 3.5 0 0 0 6.5 21h11a3.5 3.5 0 0 0 3.5-3.5v-6A3.5 3.5 0 0 0 17.5 8H16",
        "M12 15V3M8.5 6.5L12 3l3.5 3.5"
    ),
    MobileIcon.QUEUE_PLAY to listOf(
        "M3 4l5 2.5L3 9zM11 6.5h10M3 12.5h18M3 16.5h18M3 20.5h18"
    ),
    MobileIcon.HOME to listOf(
        "M4 11l8-7 8 7v9h-5v-6H9v6H4z"
    ),
    MobileIcon.FIND to listOf(
        "M17.5 11A6.5 6.5 0 1 1 4.5 11A6.5 6.5 0 1 1 17.5 11Z",
        "M16 16l4.5 4.5"
    ),
    MobileIcon.LIB to listOf(
        "M5 4v16M10 4v16M14 4.5l5.5 15.5"
    ),
    MobileIcon.NEW to listOf(
        ROUND_RECT_18,
        "M12 8v8M8 12h8"
    ),
    MobileIcon.SETTINGS to listOf(
        "M15 12A3 3 0 1 1 9 12A3 3 0 1 1 15 12Z",
        "M10.325 4.317c.426-1.756 2.924-1.756 3.35 0a1.724 1.724 0 0 0 2.573 1.066c1.543-.94 3.31.826 2.37 2.37a1.724 1.724 0 0 0 1.065 2.572c1.756.426 1.756 2.924 0 3.35a1.724 1.724 0 0 0-1.066 2.573c.94 1.543-.826 3.31-2.37 2.37a1.724 1.724 0 0 0-2.572 1.065c-.426 1.756-2.924 1.756-3.35 0a1.724 1.724 0 0 0-2.573-1.066c-1.543.94-3.31-.826-2.37-2.37a1.724 1.724 0 0 0-1.065-2.572c-1.756-.426-1.756-2.924 0-3.35a1.724 1.724 0 0 0 1.066-2.573c-.94-1.543.826-3.31 2.37-2.37 1 .608 2.296.07 2.572-1.065z"
    )
)

private val mobileIconPaths: Map<MobileIcon, List<Path>> by lazy {
    MOBILE_ICON_PATH_DATA.mapValues { (_, data) ->
        data.map { PathParser().parsePathString(it).toPath() }
    }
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
    val strokePx = MOBILE_ICON_STROKE.dp.toPx()
    val paths = mobileIconPaths[icon].orEmpty()
    withTransform({ scale(u, u, pivot = Offset.Zero) }) {
        val stroke = Stroke(
            width = strokePx / u,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        paths.forEach { path ->
            drawPath(path, tint, style = stroke)
        }
    }
}

/** Botón circular con icono propio, misma geometría que [MobileIconButton] de TV. */
@Composable
fun MobileIconButton(
    icon: MobileIcon,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 44.dp,
    tint: Color = MobileText,
    background: Color = Color.Transparent,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        MobileIconView(
            icon = icon,
            tint = if (enabled) tint else tint.copy(alpha = 0.35f),
            modifier = Modifier.size(size * 0.46f)
        )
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

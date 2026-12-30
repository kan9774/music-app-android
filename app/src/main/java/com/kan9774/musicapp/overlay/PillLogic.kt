package com.kan9774.musicapp.overlay

import androidx.media3.common.Player
import kotlin.math.abs

/** Tamaño actual de la píldora flotante. */
enum class PillSize { SMALL, LARGE }

/** Acción resultante de un gesto o toque sobre la píldora. */
enum class PillAction {
    NONE,
    EXPAND,
    SHRINK,
    NEXT,
    PREVIOUS,
    OPEN_APP,
    TOGGLE_PLAY_PAUSE
}

/**
 * Reglas puras de la píldora: cuándo se muestra, cómo se interpretan los gestos
 * y dónde está el botón de pausa/play. Sin Android para poder probarlas en JVM.
 */
object PillLogic {
    const val AUTO_SHRINK_MS = 5_000L

    /** Un gesto es horizontal o vertical solo si un eje domina claramente al otro. */
    const val AXIS_RATIO = 1.25f

    fun shouldShowPill(hasMedia: Boolean, playbackState: Int): Boolean =
        hasMedia &&
            playbackState != Player.STATE_IDLE &&
            playbackState != Player.STATE_ENDED

    /**
     * Clasifica el desplazamiento total de un toque al levantar el dedo.
     * [slopPx] distingue toque de arrastre; [swipePx] es el mínimo para cambiar
     * de tamaño o de tema. Si el movimiento es ambiguo (diagonal) no hace nada.
     */
    fun classifyGesture(
        dx: Float,
        dy: Float,
        slopPx: Float,
        swipePx: Float,
        expanded: Boolean,
        tapInPlayButton: Boolean
    ): PillAction {
        val absDx = abs(dx)
        val absDy = abs(dy)

        if (absDx < slopPx && absDy < slopPx) {
            return when {
                !expanded -> PillAction.EXPAND
                tapInPlayButton -> PillAction.TOGGLE_PLAY_PAUSE
                else -> PillAction.OPEN_APP
            }
        }

        if (absDx >= swipePx && absDx >= absDy * AXIS_RATIO) {
            return if (dx > 0f) PillAction.NEXT else PillAction.PREVIOUS
        }

        if (absDy >= swipePx && absDy >= absDx * AXIS_RATIO) {
            return if (!expanded) {
                if (dy > 0f) PillAction.EXPAND else PillAction.NONE
            } else {
                if (dy < 0f) PillAction.SHRINK else PillAction.NONE
            }
        }

        return PillAction.NONE
    }

    /** Misma geometría que dibuja el botón pausa/play en la píldora grande. */
    fun isInPlayButton(
        x: Float,
        y: Float,
        viewWidth: Int,
        viewHeight: Int,
        radiusPx: Float,
        marginPx: Float
    ): Boolean {
        val cx = viewWidth - marginPx - radiusPx
        val cy = viewHeight / 2f
        val dx = x - cx
        val dy = y - cy
        return dx * dx + dy * dy <= radiusPx * radiusPx
    }
}

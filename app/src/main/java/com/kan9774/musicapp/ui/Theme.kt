package com.kan9774.musicapp.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Paleta fija de la app: siempre oscura.
val AppBackground = Color(0xFF0E0D0D)
val AppSurface = Color(0xFF1B1716)
val AppSurfaceFocused = Color(0xFF2B2422)
val AppText = Color(0xFFF6F1EF)
val AppTextSecondary = Color(0xFFA9A09D)
val AppLine = Color(0x26FFFFFF) // blanco al 15%
val AppAccentDefault = Color(0xFFFF5522)
val AppOnAccent = Color(0xFF0E0D0D)
val AppError = Color(0xFFF87171)
val AppErrorContainer = Color(0xFF2A1414)

const val SIDE_MARGIN_DP = 48
const val VERTICAL_MARGIN_DP = 27
const val MENU_WIDTH_DP = 140
const val NOW_PLAYING_HEIGHT_DP = 64

// Alias usados por la pantalla de conexión.
val NearBlack = AppBackground
val MutedText = AppTextSecondary
val ErrorColor = AppError
val ErrorContainer = AppErrorContainer

/** Colores de acento de la app iOS, en el mismo orden y con los mismos valores. */
enum class AccentOption(val label: String, val color: Color) {
    CORAL("Coral", Color(0xFFFF5522)),
    BLUE("Azul", Color(0xFF2E83FF)),
    MAGENTA("Magenta", Color(0xFFFF007A)),
    GREEN("Verde", Color(0xFF09E35A));

    companion object {
        fun fromStored(raw: String?): AccentOption =
            entries.firstOrNull { it.name == raw } ?: CORAL
    }
}

val LocalAccent = staticCompositionLocalOf { AppAccentDefault }

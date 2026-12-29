package com.kan9774.musicapp.ui.mobile

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/**
 * Iconos de la barra inferior de celular: mismos dibujos y etiquetas, trazo 1.25,
 * sin relleno. El estado activo/inactivo solo cambia el color (blanco/gris).
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun MobileTabIcon(
    tab: MobileTab,
    selected: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val icon = when (tab) {
        MobileTab.HOME -> MobileIcon.HOME
        MobileTab.SEARCH -> MobileIcon.FIND
        MobileTab.LIBRARY -> MobileIcon.LIB
        MobileTab.CREATE -> MobileIcon.NEW
    }
    MobileIconView(icon = icon, tint = tint, modifier = modifier)
}

package com.kan9774.musicapp.ui

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.kan9774.musicapp.R

/** Tipografía Inter incluida en la app (celular). */
val InterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold)
)

/** Tipografía Material de celular: todos los estilos usan Inter. */
val InterTypography: Typography = Typography().let { base ->
    base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = InterFontFamily),
        displayMedium = base.displayMedium.copy(fontFamily = InterFontFamily),
        displaySmall = base.displaySmall.copy(fontFamily = InterFontFamily),
        headlineLarge = base.headlineLarge.copy(fontFamily = InterFontFamily),
        headlineMedium = base.headlineMedium.copy(fontFamily = InterFontFamily),
        headlineSmall = base.headlineSmall.copy(fontFamily = InterFontFamily),
        titleLarge = base.titleLarge.copy(fontFamily = InterFontFamily),
        titleMedium = base.titleMedium.copy(fontFamily = InterFontFamily),
        titleSmall = base.titleSmall.copy(fontFamily = InterFontFamily),
        bodyLarge = base.bodyLarge.copy(fontFamily = InterFontFamily),
        bodyMedium = base.bodyMedium.copy(fontFamily = InterFontFamily),
        bodySmall = base.bodySmall.copy(fontFamily = InterFontFamily),
        labelLarge = base.labelLarge.copy(fontFamily = InterFontFamily),
        labelMedium = base.labelMedium.copy(fontFamily = InterFontFamily),
        labelSmall = base.labelSmall.copy(fontFamily = InterFontFamily)
    )
}

package com.kan9774.musicapp.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap

/** Color promedio de una portada, calculado sobre una miniatura de 8x8 como en iOS. */
object ArtworkColor {
    fun averageColor(image: ImageBitmap): Color? = runCatching {
        averageColor(image.asAndroidBitmap())
    }.getOrNull()

    fun averageColor(bitmap: Bitmap): Color? {
        if (bitmap.width <= 0 || bitmap.height <= 0) return null
        val side = 8
        val scaled = Bitmap.createScaledBitmap(bitmap, side, side, false)
        val pixels = IntArray(side * side)
        scaled.getPixels(pixels, 0, side, 0, 0, side, side)
        if (scaled !== bitmap) scaled.recycle()

        var red = 0.0
        var green = 0.0
        var blue = 0.0
        var weight = 0.0
        for (pixel in pixels) {
            val alpha = ((pixel ushr 24) and 0xFF) / 255.0
            if (alpha <= 0.01) continue
            red += ((pixel shr 16) and 0xFF) * alpha
            green += ((pixel shr 8) and 0xFF) * alpha
            blue += (pixel and 0xFF) * alpha
            weight += alpha
        }
        if (weight <= 0.0) return null
        val divisor = weight * 255.0
        return Color(
            red = (red / divisor).toFloat(),
            green = (green / divisor).toFloat(),
            blue = (blue / divisor).toFloat(),
            alpha = 1f
        )
    }

    /** Fondo oscuro teñido con el color de la portada. */
    fun tintedBackground(coverColor: Color?): Color {
        if (coverColor == null) return AppBackground
        val tinted = lerpColor(AppBackground, coverColor, 0.22f)
        return tinted
    }

    private fun lerpColor(start: Color, stop: Color, fraction: Float): Color =
        Color(
            red = start.red + (stop.red - start.red) * fraction,
            green = start.green + (stop.green - start.green) * fraction,
            blue = start.blue + (stop.blue - start.blue) * fraction,
            alpha = 1f
        )
}

/** Tamaño de píxeles de portada según el tamaño mostrado, como en la app iOS. */
fun coverPixelSize(displaySizeDp: Int): Int = when {
    displaySizeDp > 120 -> 600
    displaySizeDp > 60 -> 300
    else -> 96
}

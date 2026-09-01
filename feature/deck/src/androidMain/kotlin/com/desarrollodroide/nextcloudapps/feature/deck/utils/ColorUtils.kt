package com.desarrollodroide.nextcloudapps.feature.deck.utils

import androidx.compose.ui.graphics.Color

object ColorUtils {
    fun parseColorString(colorString: String): Color {
        return try {
            val cleanColor = if (colorString.startsWith("#")) colorString else "#$colorString"
            Color(cleanColor.removePrefix("#").toLong(16) or 0xFF000000)
        } catch (e: Exception) {
            Color(0xFF0082C9) // Default blue color
        }
    }

    fun darkenColor(color: Color, factor: Float): Color {
        return Color(
            red = (color.red * (1 - factor)).coerceIn(0f, 1f),
            green = (color.green * (1 - factor)).coerceIn(0f, 1f),
            blue = (color.blue * (1 - factor)).coerceIn(0f, 1f),
            alpha = color.alpha
        )
    }

    fun getContrastColor(color: Color): Color {
        val luma = 0.2126 * color.red + 0.7152 * color.green + 0.0722 * color.blue
        return if (luma > 0.5) Color.Black else Color.White
    }
}

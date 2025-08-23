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
}

package com.desarrollodroide.nextcloudapps.deck.ui.utils

import androidx.compose.ui.graphics.Color

fun parseHexColor(hexColor: String): Color {
    val cleanHex = if (hexColor.startsWith("#")) {
        hexColor.substring(1)
    } else {
        hexColor
    }
    
    return try {
        val colorLong = cleanHex.toLong(16)
        if (cleanHex.length == 6) {
            Color(0xFF000000 or colorLong)
        } else {
            Color(colorLong)
        }
    } catch (e: Exception) {
        Color.Gray
    }
}

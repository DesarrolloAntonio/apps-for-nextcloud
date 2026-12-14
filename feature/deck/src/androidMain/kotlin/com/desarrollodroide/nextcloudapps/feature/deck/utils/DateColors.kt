package com.desarrollodroide.nextcloudapps.feature.deck.utils

import androidx.compose.ui.graphics.Color

/**
 * The part of [DateUtils] that paints. It is separate because `DateUtils` is used by the
 * ViewModels, which are commonMain, and this returns `Color`: Compose, and therefore androidMain.
 */
object DateColors {

    /**
     * Get colors based on proximity level
     * Returns a pair of (backgroundColor, textColor)
     */
    fun getProximityColors(proximityLevel: Int, alpha: Float = 1f): Pair<Color, Color> {
        return when (proximityLevel) {
            0 -> { // Overdue - Red
                Color(0xFFE53935).copy(alpha = 0.1f * alpha) to
                Color(0xFFE53935).copy(alpha = alpha)
            }
            1 -> { // Today - Orange
                Color(0xFFFF6F00).copy(alpha = 0.1f * alpha) to
                Color(0xFFFF6F00).copy(alpha = alpha)
            }
            2 -> { // Tomorrow - Yellow
                Color(0xFFFFA000).copy(alpha = 0.1f * alpha) to
                Color(0xFFFFA000).copy(alpha = alpha)
            }
            else -> { // Future - Normal/Blue
                Color(0xFF2196F3).copy(alpha = 0.1f * alpha) to
                Color(0xFF2196F3).copy(alpha = alpha)
            }
        }
    }

    fun getDateColors(dateString: String?, alpha: Float = 1f): Pair<Color, Color> {
        val level = DateUtils.getProximityLevel(dateString)
        return getProximityColors(level, alpha)
    }
}

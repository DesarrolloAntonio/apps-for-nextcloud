package com.desarrollodroide.nextcloudapps.feature.deck.utils

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.desarrollodroide.nextcloudapps.deck.R

/** The colors that the user has chosen for a board, a label or a card. */
object ColorUtils {

    private val DefaultBoardColor = Color(0xFF0082C9)

    /**
     * The colors of the server come in hexadecimal, with '#' or without it.
     *
     * @param fallback for one that cannot be read.
     */
    fun parseColorString(colorString: String, fallback: Color = DefaultBoardColor): Color =
        try {
            Color(colorString.removePrefix("#").toLong(16) or 0xFF000000)
        } catch (e: NumberFormatException) {
            fallback
        }

    /** Black or white, for the text of a label on the board. */
    fun getContrastColor(color: Color): Color {
        val luma = 0.2126 * color.red + 0.7152 * color.green + 0.0722 * color.blue
        return if (luma > 0.5) Color.Black else Color.White
    }

    /** Almost black or white, for what goes over a big patch of [background], which can even be yellow. */
    fun contentColorOn(background: Color): Color =
        if (background.luminance() > 0.45f) Color(0xFF231917) else Color.White

    /** Its name, so that the user is not told a hexadecimal. */
    @StringRes
    fun nameOf(hex: String): Int = when (hex.removePrefix("#").uppercase()) {
        "31CC7C", "38CE3C" -> R.string.deck_color_green
        "317CCC", "0082C9" -> R.string.deck_color_blue
        "FF7A66" -> R.string.deck_color_coral
        "FF6347" -> R.string.deck_color_red
        "F1DB50", "F39C12" -> R.string.deck_color_yellow
        "7C31CC", "9B59B6" -> R.string.deck_color_purple
        "CC317C", "E91E63" -> R.string.deck_color_pink
        "31CCC7" -> R.string.deck_color_cyan
        "1ABC9C" -> R.string.deck_color_teal
        "CC7C31", "FFA500" -> R.string.deck_color_orange
        "795548" -> R.string.deck_color_brown
        "607D8B" -> R.string.deck_color_blue_gray
        "808080" -> R.string.deck_color_gray
        "000000" -> R.string.deck_color_black
        else -> R.string.deck_color_custom
    }
}

package com.desarrollodroide.nextcloudapps.feature.login.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LoginBackgroundTest {

    private val terracotta = Color(0xFF9B4521)
    private val peach = Color(0xFFFFB59B)

    @Test
    fun light_theme_white_can_be_read_on_all_of_it() {
        assertWhiteCanBeRead(loginBackgroundColors(primary = terracotta, inversePrimary = peach))
    }

    @Test
    fun dark_theme_white_can_be_read_on_all_of_it() {
        assertWhiteCanBeRead(loginBackgroundColors(primary = peach, inversePrimary = terracotta))
    }

    @Test
    fun light_theme_starts_with_the_primary_color() {
        assertEquals(terracotta, loginBackgroundColors(primary = terracotta, inversePrimary = peach).first())
    }

    private fun assertWhiteCanBeRead(colors: List<Color>) = colors.forEach { color ->
        val contrast = 1.05f / (color.luminance() + 0.05f)
        assertTrue(contrast >= 4.5f, "White on $color has a contrast of $contrast")
    }
}

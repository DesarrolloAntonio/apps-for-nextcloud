package com.desarrollodroide.nextcloudapps.feature.deck.utils

import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.cardColorPalette
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.presetColors
import kotlin.test.Test
import kotlin.test.assertEquals

class ColorNamesTest {

    @Test
    fun `every color that is offered has a name of its own`() {
        listOf(cardColorPalette, presetColors).forEach { palette ->
            val names = palette.map(ColorUtils::nameOf)

            assertEquals(palette.size, names.toSet().size)
            assertEquals(-1, names.indexOf(R.string.deck_color_custom))
        }
    }
}

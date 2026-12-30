package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.presetColors
import kotlin.test.Test
import kotlin.test.assertEquals

class SimpleColorPickerTest {

    @Test
    fun `a color that is only looked at does not change`() {
        (presetColors + listOf("000000", "ffffff", "808080", "ff0000", "00ff00", "0000ff")).forEach { hex ->
            assertEquals(hex, hsvOf(hex).toHex())
        }
    }

    @Test
    fun `from the mark inwards the edges are the ends of the scale`() {
        assertEquals(0f, fractionAt(position = 0f, length = 100f, radius = 10f))
        assertEquals(0f, fractionAt(position = 10f, length = 100f, radius = 10f))
        assertEquals(0.5f, fractionAt(position = 50f, length = 100f, radius = 10f))
        assertEquals(1f, fractionAt(position = 95f, length = 100f, radius = 10f))
    }

    @Test
    fun `the mark never leaves the panel`() {
        assertEquals(10f, markAt(fraction = 0f, length = 100f, radius = 10f))
        assertEquals(50f, markAt(fraction = 0.5f, length = 100f, radius = 10f))
        assertEquals(90f, markAt(fraction = 1f, length = 100f, radius = 10f))
    }
}

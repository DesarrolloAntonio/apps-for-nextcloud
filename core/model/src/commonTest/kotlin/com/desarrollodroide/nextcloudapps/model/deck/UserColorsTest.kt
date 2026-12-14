package com.desarrollodroide.nextcloudapps.model.deck

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The avatar color is how you recognize someone at a glance, so the only thing that really matters
 * is that it **does not change**: neither between launches nor between platforms. On iOS it
 * changed on every launch, because Swift's `hashValue` has a random per-process seed.
 */
class UserColorsTest {

    @Test
    fun `the same uid always gives the same color`() {
        val once = userColorHex("testuser")
        repeat(50) {
            assertEquals(once, userColorHex("testuser"), "the color must not flicker")
        }
    }

    @Test
    fun `different uids do not all land on the same color`() {
        // The negative pair: if it returned a constant, the test above would pass anyway and all the
        // avatars would be the same color, which is exactly the bug `UserAvatar.kt` had.
        val colors = listOf("ana", "bruno", "carla", "diego", "elena", "marta", "testuser")
            .map { userColorHex(it) }
            .toSet()

        assertTrue(colors.size > 1, "all users got the same color")
    }

    @Test
    fun `the color is a six digit hexadecimal without a hash sign`() {
        // Swift puts it in `Color(hex:)` and Android parses it with `toLong(16)`: if a hash sign or a
        // short value slipped in, one of the two would crash.
        val hex = userColorHex("whoever.it.is")
        assertEquals(6, hex.length, "must be RRGGBB")
        assertTrue(hex.all { it in "0123456789ABCDEFabcdef" }, "not hexadecimal: $hex")
    }

    @Test
    fun `an empty uid does not crash`() {
        assertEquals(6, userColorHex("").length)
    }

    @Test
    fun `the initial comes from the display name and otherwise from the uid`() {
        assertEquals("A", userInitial("Ana Perez", "aperez"))
        assertEquals("A", userInitial(null, "aperez"), "without a name, the one from the uid")
        assertEquals("A", userInitial("   ", "aperez"), "a blank name is not valid")
        assertEquals("?", userInitial(null, ""))
    }
}

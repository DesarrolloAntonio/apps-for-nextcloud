package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.adaptive

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AddButtonVisibilityTest {

    /** Whether it is visible at each of the positions the list goes through, after starting at the top. */
    private fun visibleAt(vararg positions: Pair<Int, Int>): List<Boolean> =
        positions.map { (index, offset) -> ListPosition(index, offset) }
            .runningFold(AddButtonVisibility(), AddButtonVisibility::at)
            .drop(1)
            .map { it.isVisible }

    @Test
    fun `going down it does not come back when the list passes to the next item`() {
        // The offset is the one of the first item in view: on passing to the next one it starts again from 0.
        assertEquals(
            listOf(false, false, false, false),
            visibleAt(1 to 50, 1 to 250, 2 to 5, 2 to 40)
        )
    }

    @Test
    fun `going up it comes back also when the list passes to the previous item`() {
        assertEquals(listOf(false, true, true), visibleAt(5 to 20, 4 to 250, 4 to 100))
    }

    @Test
    fun `at the top it is always there`() {
        assertEquals(listOf(true, false, true), visibleAt(0 to 200, 3 to 100, 0 to 105))
    }

    @Test
    fun `a finger that trembles does not move it`() {
        val hidden = AddButtonVisibility().at(ListPosition(3, 100))
        assertFalse(hidden.isVisible)

        assertEquals(hidden, hidden.at(ListPosition(3, 92)))
        // Slowly is not trembling: what counts is how far it has got since the last time.
        assertTrue(hidden.at(ListPosition(3, 92)).at(ListPosition(3, 85)).isVisible)
    }
}

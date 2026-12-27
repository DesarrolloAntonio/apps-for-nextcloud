package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.runtime.saveable.SaverScope
import kotlin.test.Test
import kotlin.test.assertEquals

class CloneBoardOptionsTest {

    @Test
    fun `without the cards nothing of what they have is cloned`() {
        val options = CloneBoardOptions(includeArchivedCards = true, moveAllCardsToFirstStack = true).withCards(false)

        assertEquals(
            CloneBoardOptions(
                cloneCards = false,
                cloneAssignments = false,
                cloneLabels = false,
                cloneDueDates = false,
                includeArchivedCards = false,
                moveAllCardsToFirstStack = false
            ),
            options
        )
    }

    @Test
    fun `each option comes back in its place`() {
        val all = CloneBoardOptions(false, false, false, false, false, false)
        val onlyOne = listOf(
            all.copy(cloneCards = true),
            all.copy(cloneAssignments = true),
            all.copy(cloneLabels = true),
            all.copy(cloneDueDates = true),
            all.copy(includeArchivedCards = true),
            all.copy(moveAllCardsToFirstStack = true)
        )

        onlyOne.forEach { options ->
            val saved = with(CloneBoardOptionsSaver) { SaverScope { true }.save(options) }
            assertEquals(options, CloneBoardOptionsSaver.restore(checkNotNull(saved)))
        }
    }
}

package com.desarrollodroide.nextcloudapps.feature.deck.ui.models

import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.testBoard
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperationType
import com.desarrollodroide.nextcloudapps.model.text.UiText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BoardListTest {

    private val state = DeckUiState(
        boards = listOf(
            testBoard(id = 1, title = "Home"),
            testBoard(id = 2, title = "Old house", archived = true),
            testBoard(id = 3, title = "Work")
        )
    )

    private fun pending(type: PendingSyncOperationType, id: Int) = PendingSyncOperation(
        id = "$type-$id",
        type = type,
        title = UiText.Raw(""),
        description = UiText.Raw(""),
        entityId = id,
        timestamp = 0
    )

    @Test
    fun `without a search every board is there and the archived ones are apart`() {
        assertEquals(listOf(1, 3), state.activeBoards.map { it.id })
        assertEquals(listOf(2), state.archivedBoards.map { it.id })
    }

    @Test
    fun `the search looks at the title in both and does not mind the case`() {
        val searching = state.copy(searchQuery = "HO")

        assertEquals(listOf(1), searching.activeBoards.map { it.id })
        assertEquals(listOf(2), searching.archivedBoards.map { it.id })
    }

    @Test
    fun `only blanks are not a search`() {
        assertEquals(listOf(1, 3), state.copy(searchQuery = "  ").activeBoards.map { it.id })
    }

    @Test
    fun `a board has something to upload only for its own changes`() {
        val operations = listOf(
            pending(PendingSyncOperationType.BOARD_UPDATE, 1),
            pending(PendingSyncOperationType.BOARD_CREATE, -4),
            pending(PendingSyncOperationType.CARD_UPDATE, 3),
            pending(PendingSyncOperationType.STACK_DELETE, 2)
        )

        assertEquals(setOf(1, -4), operations.boardIds)
        assertTrue(emptyList<PendingSyncOperation>().boardIds.isEmpty())
    }
}

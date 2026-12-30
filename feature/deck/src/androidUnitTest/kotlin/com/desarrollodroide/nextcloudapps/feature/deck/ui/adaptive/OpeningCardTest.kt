package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.BoardUiState
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.testBoard
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.testStack
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A card that is not there is only gone when its board has been read. */
class OpeningCardTest {

    private val loaded = BoardUiState(
        board = testBoard(id = 1),
        allStacks = listOf(testStack(boardId = 1)),
        stacksReady = true
    )

    @Test
    fun `with its board on screen the card is gone`() = assertFalse(loaded.isOpening(boardId = 1))

    @Test
    fun `until the lists arrive it is still opening`() =
        assertTrue(BoardUiState(board = testBoard(id = 1)).isOpening(boardId = 1))

    @Test
    fun `with the previous board still there it is still opening`() = assertTrue(loaded.isOpening(boardId = 2))

    @Test
    fun `with only the lists of the previous board it is still opening`() =
        assertTrue(loaded.copy(board = null).isOpening(boardId = 2))

    @Test
    fun `a board that could not be read does not leave it opening for ever`() =
        assertFalse(BoardUiState(stacksReady = true).isOpening(boardId = 1))
}

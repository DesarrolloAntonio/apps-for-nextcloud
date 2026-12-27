package com.desarrollodroide.nextcloudapps.feature.deck.ui.models

import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperationType

/** The ones that the search lets through, without the archived ones. */
val DeckUiState.activeBoards: List<Board>
    get() = foundBoards.filter { !it.archived }

/** The ones that the search lets through, and are apart. */
val DeckUiState.archivedBoards: List<Board>
    get() = foundBoards.filter { it.archived }

private val DeckUiState.foundBoards: List<Board>
    get() = if (searchQuery.isBlank()) boards else boards.filter { it.title.contains(searchQuery, ignoreCase = true) }

/** The boards with a change of their own to upload. The ones of their lists and cards do not count. */
val List<PendingSyncOperation>.boardIds: Set<Int>
    get() = filter { it.type in BOARD_OPERATIONS }.map { it.entityId }.toSet()

private val BOARD_OPERATIONS = setOf(
    PendingSyncOperationType.BOARD_CREATE,
    PendingSyncOperationType.BOARD_UPDATE,
    PendingSyncOperationType.BOARD_DELETE
)

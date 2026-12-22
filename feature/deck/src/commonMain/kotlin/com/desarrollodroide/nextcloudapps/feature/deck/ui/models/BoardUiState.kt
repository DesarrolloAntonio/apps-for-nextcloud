package com.desarrollodroide.nextcloudapps.feature.deck.ui.models

import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.text.UiText

/** The open board as the screen draws it. */
data class BoardUiState(
    val board: Board? = null,
    val stacks: List<Stack> = emptyList(),
    /**
     * The **unfiltered** columns, for what needs the whole board.
     *
     * The "Reorder lists" sheet must not use `stacks`, which is filtered by the search: with text
     * in the search box it would reorder a subset by numbering it 0..n-1, and the hidden columns
     * would keep their old numbers, so the order ending up on the server would be neither the
     * previous one nor the one the user just set.
     */
    val allStacks: List<Stack> = emptyList(),
    val isLoading: Boolean = true, // Start as true to show loading initially
    val error: UiText? = null,
    val showArchivedCards: Boolean = false,
    val showCardCoverImages: Boolean = true,
    val isCompactMode: Boolean = false,
    val filterByTags: Set<Label> = emptySet(),
    val filterByUsers: Set<Owner> = emptySet(),
    val filterByStatus: CardFilterStatus = CardFilterStatus.ALL,
    val filterByDueDate: DueDateFilter = DueDateFilter.ALL,
    val hasActiveFilters: Boolean = false,
    /** Board search text (empty = not searching). */
    val boardSearchQuery: String = "",
    /**
     * Count for the filter badge. It is derived in the uiState combine so that the badge recomposes when filters
     * change.
     */
    val activeFiltersCount: Int = 0,
    val initialLoadComplete: Boolean = false,
    val stacksReady: Boolean = false // True when stacks for current board have loaded
)

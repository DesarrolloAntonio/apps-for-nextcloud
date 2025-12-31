package com.desarrollodroide.nextcloudapps.feature.deck.ui

import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive.DeckAdaptiveScreen
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardsListViewModel

/**
 * Android implementation of DeckBoardsScreen.
 * Uses DeckAdaptiveScreen which automatically adapts:
 * - On tablets: Shows list-detail layout with boards and workspace side by side
 * - On phones: Shows full-screen navigation (handled by Material 3 Adaptive)
 */
@Composable
actual fun DeckBoardsScreen(
    viewModel: BoardsListViewModel,
    onBoardClick: (Int) -> Unit,
    onBackClick: () -> Unit,
    onBoardDetailsClick: (Int) -> Unit,
    onUpcomingCardsClick: () -> Unit,
    onNavigateToCardDetails: (boardId: Int, cardId: Int) -> Unit
) {
    DeckAdaptiveScreen(
        boardsListViewModel = viewModel,
        onBackClick = onBackClick,
        onBoardDetailsClick = onBoardDetailsClick,
        onUpcomingCardsClick = onUpcomingCardsClick
    )
}

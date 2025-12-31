package com.desarrollodroide.nextcloudapps.feature.deck.ui

import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.deck.ui.screens.BoardListScreen
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardsListViewModel

/**
 * iOS implementation of DeckBoardsScreen.
 * Uses the traditional BoardListScreen with full-screen navigation.
 * iOS adaptive layouts should be handled by SwiftUI native code if needed.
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
    BoardListScreen(
        viewModel = viewModel,
        onBoardClick = onBoardClick,
        onBackClick = onBackClick,
        onBoardDetailsClick = onBoardDetailsClick,
        onUpcomingCardsClick = onUpcomingCardsClick
    )
}

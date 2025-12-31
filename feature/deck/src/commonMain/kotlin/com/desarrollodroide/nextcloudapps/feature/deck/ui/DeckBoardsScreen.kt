package com.desarrollodroide.nextcloudapps.feature.deck.ui

import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardsListViewModel

/**
 * Platform-specific composable for the Deck boards screen.
 * On Android tablets: Uses NavigableListDetailPaneScaffold for adaptive layout
 * On phones and other platforms: Uses the traditional BoardListScreen
 *
 * @param viewModel ViewModel for the boards list
 * @param onBoardClick Callback when a board is clicked
 * @param onBackClick Callback when back is pressed
 * @param onBoardDetailsClick Callback when board details is requested
 * @param onUpcomingCardsClick Callback when upcoming cards is clicked
 * @param onNavigateToCardDetails Callback when navigating to card details
 */
@Composable
expect fun DeckBoardsScreen(
    viewModel: BoardsListViewModel,
    onBoardClick: (Int) -> Unit,
    onBackClick: () -> Unit,
    onBoardDetailsClick: (Int) -> Unit,
    onUpcomingCardsClick: () -> Unit,
    onNavigateToCardDetails: (boardId: Int, cardId: Int) -> Unit
)

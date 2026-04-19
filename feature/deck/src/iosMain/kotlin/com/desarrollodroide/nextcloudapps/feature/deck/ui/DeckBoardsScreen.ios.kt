package com.desarrollodroide.nextcloudapps.feature.deck.ui

import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardsListViewModel

/**
 * iOS stub — the Deck Boards UI on iOS is implemented in SwiftUI
 * (`iosApp/Features/Deck/Views/`), not Compose. This `actual` exists only to
 * satisfy the `expect fun DeckBoardsScreen` declaration so the shared framework
 * compiles for the iOS target; it is never invoked at runtime.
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
    // Intentionally empty — see KDoc above.
}

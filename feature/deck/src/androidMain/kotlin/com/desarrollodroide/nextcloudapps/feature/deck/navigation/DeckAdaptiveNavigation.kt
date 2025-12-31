package com.desarrollodroide.nextcloudapps.feature.deck.navigation

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.navArgument
import com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive.DeckAdaptiveScreen
import com.desarrollodroide.nextcloudapps.feature.deck.ui.screens.BoardDetailsScreen
import com.desarrollodroide.nextcloudapps.feature.deck.ui.screens.UpcomingCardsScreen
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardsListViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.UpcomingCardsViewModel
import com.desarrollodroide.nextcloudapps.navigation.NavigationRoutes
import org.koin.compose.koinInject

/**
 * Navigation graph for Deck with adaptive layout support.
 * Uses NavigableListDetailPaneScaffold for tablets to show boards and workspace side by side.
 * Falls back to full-screen navigation on phones.
 *
 * @param navigator The DeckNavigator for handling navigation actions
 */
fun NavGraphBuilder.deckAdaptiveNavGraph(
    navigator: DeckNavigator
) {
    navigation(
        startDestination = NavigationRoutes.Deck.boards,
        route = NavigationRoutes.Deck.graph
    ) {
        // Main adaptive screen: List + Detail
        // On tablets: Shows boards list on left, workspace on right
        // On phones: Material 3 Adaptive handles full-screen navigation automatically
        composable(NavigationRoutes.Deck.boards) {
            val viewModel: BoardsListViewModel = koinInject()

            DeckAdaptiveScreen(
                boardsListViewModel = viewModel,
                onBackClick = {
                    navigator.navigateUp()
                },
                onBoardDetailsClick = { boardId ->
                    navigator.navigateToBoardDetails(boardId)
                },
                onUpcomingCardsClick = {
                    navigator.navigateToUpcomingCards()
                }
            )
        }

        // Board details screen (full screen overlay)
        composable(
            route = NavigationRoutes.Deck.boardDetails,
            arguments = listOf(
                navArgument("boardId") { type = NavType.IntType }
            )
        ) { navBackStackEntry ->
            val boardId = navBackStackEntry.savedStateHandle.get<Int>("boardId") ?: 0

            val viewModel: BoardsListViewModel = koinInject()

            LaunchedEffect(boardId) {
                viewModel.selectBoard(boardId)
            }

            val uiState = viewModel.uiState.collectAsState()
            val board = uiState.value.selectedBoard
                ?: uiState.value.boards.find { it.id == boardId }

            if (board != null) {
                BoardDetailsScreen(
                    board = board,
                    onBackClick = {
                        navigator.navigateUp()
                    }
                )
            }
        }

        // Upcoming cards screen (full screen)
        composable(NavigationRoutes.Deck.upcomingCards) {
            val viewModel: UpcomingCardsViewModel = koinInject()

            UpcomingCardsScreen(
                viewModel = viewModel,
                onBackClick = {
                    navigator.navigateUp()
                },
                onCardClick = { boardId, cardId ->
                    navigator.navigateToCardDetails(boardId, cardId)
                }
            )
        }
    }
}

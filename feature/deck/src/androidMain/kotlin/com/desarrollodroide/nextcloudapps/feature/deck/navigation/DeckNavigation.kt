package com.desarrollodroide.nextcloudapps.feature.deck.navigation

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.navArgument
import com.desarrollodroide.nextcloudapps.feature.deck.ui.ProvideDeckSession
import com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive.DeckAdaptiveScreen
import com.desarrollodroide.nextcloudapps.feature.deck.ui.screens.BoardDetailsRoute
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardsListViewModel
import org.koin.compose.koinInject

interface DeckNavigator {
    fun navigateToBoardDetails(boardId: Int)
    fun navigateUp()
}

fun NavGraphBuilder.deckNavGraph(
    navigator: DeckNavigator
) {
    navigation(
        startDestination = DeckRoutes.BOARDS,
        route = DeckRoutes.GRAPH
    ) {
        // Boards, the open board, its cards and the upcoming cards: the panes have their own navigator.
        composable(DeckRoutes.BOARDS) {
            ProvideDeckSession {
                DeckAdaptiveScreen(
                    boardsListViewModel = koinInject(),
                    onBackClick = navigator::navigateUp,
                    onBoardDetailsClick = navigator::navigateToBoardDetails
                )
            }
        }

        composable(
            route = DeckRoutes.BOARD_DETAILS,
            arguments = listOf(
                navArgument("boardId") { type = NavType.IntType }
            )
        ) { navBackStackEntry ->
            val boardId = navBackStackEntry.savedStateHandle.get<Int>("boardId") ?: 0
            val viewModel: BoardsListViewModel = koinInject()
            LaunchedEffect(boardId) { viewModel.selectBoard(boardId) }

            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val board = uiState.selectedBoard ?: uiState.boards.find { it.id == boardId }
            if (board != null) {
                ProvideDeckSession { BoardDetailsRoute(board, viewModel, onBackClick = navigator::navigateUp) }
            }
        }
    }
}

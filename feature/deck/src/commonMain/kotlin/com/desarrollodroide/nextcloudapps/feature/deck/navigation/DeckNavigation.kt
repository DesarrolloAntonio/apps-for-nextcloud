package com.desarrollodroide.nextcloudapps.feature.deck.navigation

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.navArgument
import com.desarrollodroide.nextcloudapps.feature.deck.ui.DeckBoardsScreen
import com.desarrollodroide.nextcloudapps.feature.deck.ui.screens.BoardDetailsScreen
import com.desarrollodroide.nextcloudapps.feature.deck.ui.screens.BoardWorkspaceScreen
import com.desarrollodroide.nextcloudapps.feature.deck.ui.screens.CardDetailsScreen
import com.desarrollodroide.nextcloudapps.feature.deck.ui.screens.UpcomingCardsScreen
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardsListViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.UpcomingCardsViewModel
import com.desarrollodroide.nextcloudapps.navigation.NavigationRoutes
import org.koin.compose.koinInject

fun NavGraphBuilder.deckNavGraph(
    navigator: DeckNavigator
) {
    navigation(
        startDestination = NavigationRoutes.Deck.boards,
        route = NavigationRoutes.Deck.graph
    ) {
        // Main boards screen - uses adaptive layout on Android tablets
        composable(NavigationRoutes.Deck.boards) {
            val viewModel: BoardsListViewModel = koinInject()

            DeckBoardsScreen(
                viewModel = viewModel,
                onBoardClick = { boardId ->
                    navigator.navigateToBoardDetail(boardId)
                },
                onBackClick = {
                    navigator.navigateUp()
                },
                onBoardDetailsClick = { boardId ->
                    navigator.navigateToBoardDetails(boardId)
                },
                onUpcomingCardsClick = {
                    navigator.navigateToUpcomingCards()
                },
                onNavigateToCardDetails = { boardId, cardId ->
                    navigator.navigateToCardDetails(boardId, cardId)
                }
            )
        }
        
        composable(
            route = NavigationRoutes.Deck.boardDetail,
            arguments = listOf(
                navArgument("boardId") { type = NavType.IntType }
            )
        ) { navBackStackEntry ->
            val boardId = navBackStackEntry.savedStateHandle.get<Int>("boardId") ?: 0

            val boardContentViewModel: BoardContentViewModel = koinInject()

            LaunchedEffect(boardId) {
                boardContentViewModel.loadBoard(boardId)
            }

            BoardWorkspaceScreen(
                boardId = boardId,
                boardContentViewModel = boardContentViewModel,
                onBackClick = {
                    navigator.navigateUp()
                },
                onNavigateToCardDetails = { boardId, cardId ->
                    navigator.navigateToCardDetails(boardId, cardId)
                }
            )
        }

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

        composable(
            route = NavigationRoutes.Deck.cardDetails,
            arguments = listOf(
                navArgument("boardId") { type = NavType.IntType },
                navArgument("cardId") { type = NavType.IntType }
            )
        ) { navBackStackEntry ->
            val boardId = navBackStackEntry.savedStateHandle.get<Int>("boardId") ?: 0
            val cardId = navBackStackEntry.savedStateHandle.get<Int>("cardId") ?: 0

            val viewModel: BoardContentViewModel = koinInject()

            LaunchedEffect(boardId) {
                viewModel.loadBoard(boardId)
            }

            CardDetailsScreen(
                cardId = cardId,
                viewModel = viewModel,
                onBackClick = {
                    navigator.navigateUp()
                }
            )
        }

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
package com.desarrollodroide.nextcloudapps.feature.deck.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.navArgument
import com.desarrollodroide.nextcloudapps.feature.deck.ui.screens.BoardDetailScreen
import com.desarrollodroide.nextcloudapps.feature.deck.ui.screens.BoardDetailsScreen
import com.desarrollodroide.nextcloudapps.feature.deck.ui.screens.CardDetailsScreen
import com.desarrollodroide.nextcloudapps.feature.deck.ui.screens.DeckListBoardsScreen
import com.desarrollodroide.nextcloudapps.navigation.NavigationRoutes
import org.koin.compose.viewmodel.koinViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.DeckViewModel

fun NavGraphBuilder.deckNavGraph(
    navigator: DeckNavigator
) {
    navigation(
        startDestination = NavigationRoutes.Deck.boards,
        route = NavigationRoutes.Deck.graph
    ) {
        composable(NavigationRoutes.Deck.boards) {
            val viewModel = koinViewModel<DeckViewModel>()
            DeckListBoardsScreen(
                viewModel = viewModel,
                onBoardClick = { boardId ->
                    navigator.navigateToBoardDetail(boardId)
                },
                onBackClick = {
                    navigator.navigateUp()
                },
                onBoardDetailsClick = { boardId ->
                    navigator.navigateToBoardDetails(boardId)
                }
            )
        }
        
        composable(
            route = NavigationRoutes.Deck.boardDetail,
            arguments = listOf(
                navArgument("boardId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val boardId = backStackEntry.savedStateHandle.get<Long>("boardId") ?: 0L
            val viewModel = koinViewModel<DeckViewModel>()
            BoardDetailScreen(
                boardId = boardId,
                viewModel = viewModel,
                onBackClick = {
                    navigator.navigateUp()
                }
            )
        }
        
        composable(
            route = NavigationRoutes.Deck.boardDetails,
            arguments = listOf(
                navArgument("boardId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val boardId = backStackEntry.savedStateHandle.get<Long>("boardId") ?: 0L
            val viewModel = koinViewModel<DeckViewModel>()
            BoardDetailsScreen(
                boardId = boardId,
                viewModel = viewModel,
                onBackClick = {
                    navigator.navigateUp()
                }
            )
        }
        
        composable(
            route = NavigationRoutes.Deck.cardDetails,
            arguments = listOf(
                navArgument("cardId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val cardId = backStackEntry.savedStateHandle.get<Long>("cardId") ?: 0L
            val viewModel = koinViewModel<DeckViewModel>()
            CardDetailsScreen(
                cardId = cardId,
                viewModel = viewModel,
                onBackClick = {
                    navigator.navigateUp()
                }
            )
        }
    }
}
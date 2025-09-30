package com.desarrollodroide.nextcloudapps.feature.deck.navigation

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.navArgument
import com.desarrollodroide.nextcloudapps.feature.deck.ui.screens.BoardWorkspaceScreen
import com.desarrollodroide.nextcloudapps.feature.deck.ui.screens.BoardDetailsScreen
import com.desarrollodroide.nextcloudapps.feature.deck.ui.screens.CardDetailsScreen
import com.desarrollodroide.nextcloudapps.feature.deck.ui.screens.BoardListScreen
import com.desarrollodroide.nextcloudapps.navigation.NavigationRoutes
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardsListViewModel
import org.koin.compose.koinInject

fun NavGraphBuilder.deckNavGraph(
    navigator: DeckNavigator
) {
    navigation(
        startDestination = NavigationRoutes.Deck.boards,
        route = NavigationRoutes.Deck.graph
    ) {
        composable(NavigationRoutes.Deck.boards) { 
            // Get singleton instance - shared across screens
            val viewModel: BoardsListViewModel = koinInject()
            
            BoardListScreen(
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
                navArgument("boardId") { type = NavType.IntType }
            )
        ) { navBackStackEntry ->
            val boardId = navBackStackEntry.savedStateHandle.get<Int>("boardId") ?: 0
            
            // Get BoardContentViewModel from DI
            val boardContentViewModel: BoardContentViewModel = koinInject()
            
            // Load the board when navigating to this screen
            LaunchedEffect(boardId) {
                boardContentViewModel.loadBoard(boardId)
            }
            
            BoardWorkspaceScreen(
                boardId = boardId,
                boardContentViewModel = boardContentViewModel,
                onBackClick = {
                    navigator.navigateUp()
                },
                onNavigateToCardDetails = { cardId ->
                    navigator.navigateToCardDetails(cardId)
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
            
            // Get singleton instance - shared across screens
            val viewModel: BoardsListViewModel = koinInject()
            
            // Load the board when navigating to this screen
            LaunchedEffect(boardId) {
                viewModel.selectBoard(boardId)
            }
            
            // Get the board from the ViewModel
            val uiState = viewModel.uiState.collectAsState()
            val board = uiState.value.selectedBoard 
                ?: uiState.value.boards.find { it.id == boardId }!!
            
            BoardDetailsScreen(
                board = board,
                onBackClick = {
                    navigator.navigateUp()
                }
            )
        }
        
        composable(
            route = NavigationRoutes.Deck.cardDetails,
            arguments = listOf(
                navArgument("cardId") { type = NavType.IntType }
            )
        ) { navBackStackEntry ->
            val cardId = navBackStackEntry.savedStateHandle.get<Int>("cardId") ?: 0
            
            // Get singleton instance - shared across screens
            val viewModel: BoardsListViewModel = koinInject()
            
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
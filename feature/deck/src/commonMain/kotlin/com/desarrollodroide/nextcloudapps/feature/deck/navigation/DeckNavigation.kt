package com.desarrollodroide.nextcloudapps.feature.deck.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.navArgument
import com.desarrollodroide.nextcloudapps.navigation.NavigationRoutes

interface DeckNavigator {
    fun navigateToBoardDetail(boardId: Long)
    fun navigateUp()
}

fun NavGraphBuilder.deckNavGraph(
    navigator: DeckNavigator
) {
    navigation(
        route = NavigationRoutes.Deck.graph,
        startDestination = NavigationRoutes.Deck.boards
    ) {
        composable(route = NavigationRoutes.Deck.boards) {
            // TODO: Uncomment when DeckBoardsScreen is ready
            // DeckBoardsScreen(
            //     onBoardClick = navigator::navigateToBoardDetail
            // )
        }
        
        composable(
            route = NavigationRoutes.Deck.boardDetail,
            arguments = listOf(
                navArgument("boardId") { 
                    type = NavType.LongType 
                }
            )
        ) { backStackEntry ->
            //val boardId = backStackEntry.arguments?.getLong("boardId") ?: 0L
            // TODO: Uncomment when DeckBoardDetailScreen is ready
            // DeckBoardDetailScreen(
            //     boardId = boardId,
            //     onBackClick = navigator::navigateUp
            // )
        }
    }
}

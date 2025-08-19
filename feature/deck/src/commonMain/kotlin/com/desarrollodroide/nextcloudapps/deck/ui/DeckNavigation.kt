package com.desarrollodroide.nextcloudapps.deck.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

sealed class DeckScreen(val route: String) {
    object Boards : DeckScreen("boards")
    object BoardDetail : DeckScreen("board/{boardId}") {
        fun createRoute(boardId: Long) = "board/$boardId"
    }
    object CardDetail : DeckScreen("board/{boardId}/stack/{stackId}/card/{cardId}") {
        fun createRoute(boardId: Long, stackId: Long, cardId: Long) = 
            "board/$boardId/stack/$stackId/card/$cardId"
    }
}

@Composable
fun DeckNavigation(
    navController: NavHostController = rememberNavController()
) {
    NavHost(
        navController = navController,
        startDestination = DeckScreen.Boards.route
    ) {
        composable(DeckScreen.Boards.route) {
//            DeckBoardsScreen(
//                onBoardClick = { board ->
//                    navController.navigate(DeckScreen.BoardDetail.createRoute(board.id))
//                }
//            )
        }
        
        composable(DeckScreen.BoardDetail.route) { backStackEntry ->
//            val boardId = remember {
//                backStackEntry.arguments?.getString("boardId")?.toLongOrNull() ?: 0L
//            }
//
//            DeckBoardDetailScreen(
//                boardId = boardId,
//                onBackClick = { navController.popBackStack() },
//                onCardClick = { card ->
//                    navController.navigate(
//                        DeckScreen.CardDetail.createRoute(
//                            boardId = boardId,
//                            stackId = card.stackId,
//                            cardId = card.id
//                        )
//                    )
//                }
//            )
        }
        
        composable(DeckScreen.CardDetail.route) { backStackEntry ->
//            val boardId = remember {
//                backStackEntry.arguments?.getString("boardId")?.toLongOrNull() ?: 0L
//            }
//            val stackId = remember {
//                backStackEntry.arguments?.getString("stackId")?.toLongOrNull() ?: 0L
//            }
//            val cardId = remember {
//                backStackEntry.arguments?.getString("cardId")?.toLongOrNull() ?: 0L
//            }
//
//            DeckCardDetailScreen(
//                boardId = boardId,
//                stackId = stackId,
//                cardId = cardId,
//                onBackClick = { navController.popBackStack() }
//            )
        }
    }
}

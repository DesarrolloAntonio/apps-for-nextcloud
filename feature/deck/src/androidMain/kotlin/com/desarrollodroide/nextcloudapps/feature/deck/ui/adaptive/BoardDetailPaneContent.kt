package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.runtime.*
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel

/**
 * Content for the detail pane in the adaptive layout.
 * Contains a NavHost for navigating between BoardWorkspace and CardDetails.
 *
 * @param boardId The ID of the board to display
 * @param boardContentViewModel ViewModel for board content
 * @param onBackToList Callback when navigating back to the list (on compact screens)
 */
@Composable
fun BoardDetailPaneContent(
    boardId: Int,
    boardContentViewModel: BoardContentViewModel,
    onBackToList: () -> Unit
) {
    val detailNavController = rememberNavController()

    // Load board data and reset navigation when board changes
    LaunchedEffect(boardId) {
        boardContentViewModel.loadBoard(boardId)
        // Reset navigation when the board changes
        detailNavController.popBackStack(
            route = "workspace",
            inclusive = false
        )
    }

    NavHost(
        navController = detailNavController,
        startDestination = "workspace"
    ) {
        composable("workspace") {
            BoardWorkspacePaneContent(
                boardId = boardId,
                viewModel = boardContentViewModel,
                onCardClick = { cardId ->
                    detailNavController.navigate("card/$cardId")
                },
                onBackClick = onBackToList
            )
        }

        composable(
            route = "card/{cardId}",
            arguments = listOf(navArgument("cardId") { type = NavType.IntType })
        ) { backStackEntry ->
            val cardId = backStackEntry.arguments?.getInt("cardId") ?: 0
            CardDetailsPaneContent(
                cardId = cardId,
                viewModel = boardContentViewModel,
                onBackClick = { detailNavController.popBackStack() }
            )
        }
    }
}

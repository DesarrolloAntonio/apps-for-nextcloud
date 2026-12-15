package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.activity.compose.BackHandler
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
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
 * @param isExpanded Whether the layout is in expanded mode (tablet with both panes visible)
 */
@Composable
fun BoardDetailPaneContent(
    boardId: Int,
    boardContentViewModel: BoardContentViewModel,
    onBackToList: () -> Unit,
    isExpanded: Boolean = false,
    onBoardDetailsClick: ((Int) -> Unit)? = null,
    /**
     * The open card, or null if the board is shown.
     *
     * It is kept by the adaptive screen and here it is only obeyed: rotating a phone can switch the board to two
     * panes, which recreates this composable and its `NavHost`.
     */
    openCardId: Int? = null,
    onOpenCard: (Int) -> Unit = {},
    onCloseCard: () -> Unit = {}
) {
    val detailNavController = rememberNavController()

    LaunchedEffect(boardId) { boardContentViewModel.loadBoard(boardId) }

    // The destination follows `openCardId`, also when it arrives already set after a recreation.
    LaunchedEffect(openCardId) {
        if (openCardId != null) {
            if (detailNavController.currentDestination?.route != "card/{cardId}") {
                detailNavController.navigate("card/$openCardId")
            }
        } else {
            detailNavController.popBackStack(route = "workspace", inclusive = false)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        NavHost(
            navController = detailNavController,
            startDestination = "workspace"
        ) {
            composable("workspace") {
                BoardWorkspacePaneContent(
                    boardId = boardId,
                    viewModel = boardContentViewModel,
                    onCardClick = { cardId -> onOpenCard(cardId) },
                    // Only show back button in compact mode (phones), not in expanded mode (tablets)
                    onBackClick = if (isExpanded) null else onBackToList,
                    onBoardDetailsClick = onBoardDetailsClick?.let { open -> { open(boardId) } }
                )
            }

            composable(
                route = "card/{cardId}",
                arguments = listOf(navArgument("cardId") { type = NavType.IntType })
            ) { backStackEntry ->
                val cardId = backStackEntry.arguments?.getInt("cardId") ?: 0
                // Handled by the inner NavHost, `openCardId` would keep this card and tapping it again would do
                // nothing.
                BackHandler { onCloseCard() }
                CardDetailsPaneContent(
                    openedCardId = cardId,
                    viewModel = boardContentViewModel,
                    onBackClick = { onCloseCard() }
                )
            }
        }
    }
}

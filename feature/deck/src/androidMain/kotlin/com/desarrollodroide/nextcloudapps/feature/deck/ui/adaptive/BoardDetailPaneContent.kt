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
     * The open card used to live only in this inner `NavHost`. When the phone is rotated to landscape
     * the width goes past 840 dp, the board switches to two panes, this composable is recreated
     * elsewhere and the `NavHost` goes back to "workspace": the user ended up looking at the board and
     * lost the half-written description. Now the id is kept by something that survives the
     * recreation (`rememberSaveable` in the adaptive screen) and here it is only obeyed.
     */
    openCardId: Int? = null,
    onOpenCard: (Int) -> Unit = {},
    onCloseCard: () -> Unit = {}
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
                // The system Back was handled by the inner NavHost without going through `onCloseCard`, so
                // `openCardId` kept this card. Tapping it again set the same value, the effect above did not
                // run again and nothing opened. That stale id also leaked when opening another board.
                BackHandler { onCloseCard() }
                CardDetailsPaneContent(
                    cardId = cardId,
                    viewModel = boardContentViewModel,
                    onBackClick = { onCloseCard() }
                )
            }
        }
    }
}

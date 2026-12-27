package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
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
 * @param isExpanded the list of boards is beside it, so there is no need to go back to it.
 * @param openCardId the open card, or null if the board is shown. It is kept by the adaptive screen and here it is only
 *   obeyed: rotating a phone can switch the board to two panes, which recreates this composable and its `NavHost`.
 */
@Composable
fun BoardDetailPaneContent(
    boardId: Int,
    viewModel: BoardContentViewModel,
    isExpanded: Boolean,
    openCardId: Int?,
    onOpenCard: (Int) -> Unit,
    onCloseCard: () -> Unit,
    onBackToList: () -> Unit,
    onBoardDetailsClick: (Int) -> Unit
) {
    val navController = rememberNavController()
    // The one of the whole screen of Deck: the ones inside the `NavHost` end with it.
    val screenOwner = checkNotNull(LocalViewModelStoreOwner.current)

    LaunchedEffect(boardId) { viewModel.loadBoard(boardId) }

    // The destination follows `openCardId`, also when it arrives already set after a recreation.
    LaunchedEffect(openCardId) {
        if (openCardId != null) {
            if (navController.currentDestination?.route != "card/{cardId}") {
                navController.navigate("card/$openCardId")
            }
        } else {
            navController.popBackStack(route = "workspace", inclusive = false)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        NavHost(navController = navController, startDestination = "workspace") {
            composable("workspace") {
                BoardWorkspaceRoute(
                    boardId = boardId,
                    viewModel = viewModel,
                    onCardClick = onOpenCard,
                    onBackClick = onBackToList.takeIf { !isExpanded },
                    onBoardDetailsClick = { onBoardDetailsClick(boardId) }
                )
            }

            composable(
                route = "card/{cardId}",
                arguments = listOf(navArgument("cardId") { type = NavType.IntType })
            ) { backStackEntry ->
                // Handled by the inner NavHost, `openCardId` would keep this card and tapping it again would do
                // nothing.
                BackHandler(onBack = onCloseCard)
                CardDetailsRoute(
                    openedCardId = backStackEntry.arguments?.getInt("cardId") ?: 0,
                    boardId = boardId,
                    board = viewModel,
                    owner = screenOwner,
                    onBackClick = onCloseCard
                )
            }
        }
    }
}

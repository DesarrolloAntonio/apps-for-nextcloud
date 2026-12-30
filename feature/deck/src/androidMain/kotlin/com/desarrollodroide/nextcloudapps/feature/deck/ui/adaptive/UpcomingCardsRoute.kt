package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardMenuActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CardDialogActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CardDialogs
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.UpcomingCardsUiState
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.sections
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.UpcomingCardsViewModel
import com.desarrollodroide.nextcloudapps.model.deck.Card
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** The upcoming cards and, over them, the one that is opened. @param onBackClick null with the boards in view. */
@Composable
fun UpcomingCardsRoute(viewModel: UpcomingCardsViewModel, onBackClick: (() -> Unit)?) {
    val navController = rememberNavController()
    // The one of the whole screen of Deck: the ones inside the `NavHost` end with it.
    val screenOwner = checkNotNull(LocalViewModelStoreOwner.current)

    NavHost(navController = navController, startDestination = "upcoming") {
        composable("upcoming") {
            UpcomingCardsList(
                viewModel = viewModel,
                onBackClick = onBackClick,
                onCardClick = { boardId, cardId -> navController.navigate("card/$boardId/$cardId") }
            )
        }

        composable(
            route = "card/{boardId}/{cardId}",
            arguments = listOf(
                navArgument("boardId") { type = NavType.IntType },
                navArgument("cardId") { type = NavType.IntType }
            )
        ) { backStackEntry ->
            val boardId = backStackEntry.arguments?.getInt("boardId") ?: 0
            // The one that the boards use, a Koin `single`: a card is always read from its board.
            val board: BoardContentViewModel = koinInject()
            LaunchedEffect(boardId) { board.loadBoard(boardId) }

            CardDetailsRoute(
                openedCardId = backStackEntry.arguments?.getInt("cardId") ?: 0,
                boardId = boardId,
                board = board,
                owner = screenOwner,
                onBackClick = { navController.popBackStack() }
            )
        }
    }
}

@Composable
private fun UpcomingCardsList(
    viewModel: UpcomingCardsViewModel,
    onBackClick: (() -> Unit)?,
    onCardClick: (boardId: Int, cardId: Int) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf<CardDialog?>(null) }

    LaunchedEffect(Unit) { viewModel.refresh() }

    UpcomingCardsPaneContent(
        state = state,
        actions = upcomingActions(viewModel, onCardClick, onOpenDialog = { dialog = it }),
        snackbar = rememberErrorSnackbar(state.actionError, onShown = viewModel::clearActionError),
        onBackClick = onBackClick
    )
    dialog?.let { open ->
        state.card(open.cardId)?.let { card ->
            CardDialogs(
                kind = open.kind,
                card = card,
                boardId = rememberBoardOf(card, viewModel),
                actions = CardDialogActions(
                    onRename = viewModel::updateCardTitle,
                    onMove = viewModel::moveCardToBoard,
                    onCopy = viewModel::copyCardToBoard,
                    onDelete = viewModel::deleteCard,
                    observeBoards = viewModel::getAvailableBoards,
                    loadStacks = viewModel::getStacksForBoard
                ),
                onDismiss = { dialog = null }
            )
        }
    }
}

private fun UpcomingCardsUiState.card(id: Int): Card? =
    sections.firstNotNullOfOrNull { section -> section.cards.find { it.id == id } }

/** The source board does not come with the card: it is resolved from its list. Null until then. */
@Composable
private fun rememberBoardOf(card: Card, viewModel: UpcomingCardsViewModel): Int? {
    var boardId by rememberSaveable(card.id) { mutableStateOf<Int?>(null) }
    LaunchedEffect(card.id) { boardId = viewModel.findBoardIdOfStack(card.stackId) }
    return boardId
}

@Composable
private fun upcomingActions(
    viewModel: UpcomingCardsViewModel,
    onCardClick: (boardId: Int, cardId: Int) -> Unit,
    onOpenDialog: (CardDialog) -> Unit
): UpcomingCardsActions {
    val scope = rememberCoroutineScope()
    return UpcomingCardsActions(
        onRefresh = viewModel::refresh,
        onToggleSection = viewModel::toggleSection,
        cards = CardMenuActions(
            // Its board has to be resolved first.
            onDetails = { card ->
                scope.launch {
                    viewModel.findBoardIdOfStack(card.stackId)?.let { boardId -> onCardClick(boardId, card.id) }
                }
            },
            onEditTitle = { onOpenDialog(CardDialog(CardDialog.Kind.RENAME, it.id)) },
            onAssignToMe = viewModel::assignToMe,
            onUnassignMyself = viewModel::unassignMyself,
            onToggleDone = viewModel::toggleMarkDone,
            onMoveOrCopy = { onOpenDialog(CardDialog(CardDialog.Kind.MOVE_OR_COPY, it.id)) },
            onArchive = viewModel::archiveCard,
            // Archived cards never get here: `GetUpcomingCardsUseCase` filters them out, so the menu does not show it.
            onUnarchive = {},
            onDelete = { onOpenDialog(CardDialog(CardDialog.Kind.DELETE, it.id)) }
        )
    )
}

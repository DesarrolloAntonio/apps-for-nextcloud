package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.BoardViewActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardMenuActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.isDone
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** An open board, with its ViewModel and whatever is open over it. */
@Composable
fun BoardWorkspaceRoute(
    boardId: Int,
    viewModel: BoardContentViewModel,
    onCardClick: (Int) -> Unit,
    onBackClick: (() -> Unit)?,
    onBoardDetailsClick: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val pendingItems by viewModel.pendingSyncItems.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf<BoardDialog?>(null) }
    val searchField = rememberBoardSearch(boardId, viewModel)

    BoardWorkspacePaneContent(
        state = state,
        actions = boardActions(viewModel, onCardClick, onOpen = { dialog = it }),
        searchField = searchField,
        isRefreshing = isRefreshing,
        pendingCount = pendingCount,
        snackbar = rememberBoardErrors(state.error, onRetry = viewModel::refresh, onShown = viewModel::clearError),
        onBackClick = onBackClick,
        onBoardDetailsClick = onBoardDetailsClick
    )
    BoardDialogs(
        dialog = dialog,
        boardId = boardId,
        state = state,
        pendingItems = pendingItems,
        viewModel = viewModel,
        onClearFilters = {
            viewModel.clearAllFilters()
            searchField.clearText()
        },
        onDismiss = { dialog = null }
    )
}

/** The field of the search inside the board. What is typed goes to the ViewModel, where Android and iOS share it. */
@Composable
private fun rememberBoardSearch(boardId: Int, viewModel: BoardContentViewModel): TextFieldState {
    val field = key(boardId) { rememberTextFieldState() }
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.collect { viewModel.updateBoardSearchQuery(it) }
    }
    // The ViewModel is shared by all boards: without this the filter carries over to the next
    // board you open.
    DisposableEffect(boardId) {
        onDispose { viewModel.clearBoardSearch() }
    }
    return field
}

/** Says each [error] once. */
@Composable
private fun rememberBoardErrors(error: UiText?, onRetry: () -> Unit, onShown: () -> Unit): SnackbarHostState {
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val retry = stringResource(UiR.string.common_retry)
    LaunchedEffect(error) {
        if (error == null) return@LaunchedEffect
        // A board never downloaded and offline is not an empty board; say so and offer to retry.
        if (error == UiMessage.BOARD_NOT_DOWNLOADED.text()) {
            val result = snackbar.showSnackbar(
                message = error.asString(resources),
                actionLabel = retry,
                duration = SnackbarDuration.Indefinite
            )
            if (result == SnackbarResult.ActionPerformed) {
                onShown()
                onRetry()
            }
        } else {
            snackbar.showSnackbar(message = error.asString(resources), duration = SnackbarDuration.Long)
            // Without clearing it, the same failure twice (e.g. "Show archived" offline) leaves `error` with the same
            // value: the effect does not relaunch and the second failure says nothing.
            onShown()
        }
    }
    return snackbar
}

@Composable
private fun boardActions(
    viewModel: BoardContentViewModel,
    onCardClick: (Int) -> Unit,
    onOpen: (BoardDialog) -> Unit
) = BoardActions(
    cards = CardMenuActions(
        onDetails = { onCardClick(it.id) },
        onEditTitle = { onOpen(BoardDialog.OfCard(CardDialog(CardDialog.Kind.RENAME, it.id))) },
        onAssignToMe = { viewModel.assignCurrentUserToCard(it.id, it.stackId) },
        onUnassignMyself = { viewModel.unassignCurrentUserFromCard(it.id, it.stackId) },
        onToggleDone = { viewModel.toggleCardDone(it.id, it.stackId, it.isDone) },
        onMoveOrCopy = { onOpen(BoardDialog.OfCard(CardDialog(CardDialog.Kind.MOVE_OR_COPY, it.id))) },
        onArchive = { viewModel.archiveCard(it.id, it.stackId) },
        onUnarchive = { viewModel.unarchiveCard(it.id, it.stackId) },
        onDelete = { onOpen(BoardDialog.OfCard(CardDialog(CardDialog.Kind.DELETE, it.id))) }
    ),
    lists = StackActions(
        onAdd = { onOpen(BoardDialog.NewList) },
        onAddCard = { onOpen(BoardDialog.NewCard(it.id)) },
        onRename = { onOpen(BoardDialog.RenameList(it.id)) },
        onArchiveCards = { viewModel.archiveAllCardsInStack(it.id) },
        onDelete = { onOpen(BoardDialog.DeleteList(it.id)) },
        onReorder = viewModel::reorderStacks,
        onMoveCard = viewModel::moveCard,
        onShown = viewModel::loadImagesForStack
    ),
    view = BoardViewActions(
        onToggleArchived = viewModel::toggleShowArchivedCards,
        onToggleCompact = viewModel::toggleCompactMode,
        onToggleCovers = viewModel::toggleShowCardCoverImages,
        onReorderLists = { onOpen(BoardDialog.ReorderLists) },
        onRefresh = viewModel::refresh
    ),
    onOpenFilters = { onOpen(BoardDialog.Filters) },
    onOpenPending = { onOpen(BoardDialog.Pending) }
)

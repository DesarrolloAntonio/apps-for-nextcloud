package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board.BoardMenuAction
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.BoardListContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CloneBoardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CloneBoardOptions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CreateBoardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.DeleteWithContentsDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.PendingSyncActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.PendingSyncSheet
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.RenameDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.DeckUiState
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.boardIds
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppCreateFab
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPane
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPaneBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import java.io.Serializable

/** What can be done in the list of boards. */
data class BoardListActions(
    val onQueryChange: (String) -> Unit,
    val onToggleArchived: () -> Unit,
    val onRefresh: () -> Unit,
    val onErrorShown: () -> Unit,
    val onBoardClick: (Int) -> Unit,
    val onBoardDetailsClick: (Int) -> Unit,
    val onUpcomingClick: () -> Unit,
    val boards: BoardEditActions,
    val pending: PendingSyncActions
)

/** What can be done with the boards themselves. */
data class BoardEditActions(
    val onCreate: (title: String, color: String) -> Unit,
    val onRename: (boardId: Int, title: String) -> Unit,
    val onClone: (boardId: Int, options: CloneBoardOptions) -> Unit,
    val onArchive: (Int) -> Unit,
    val onUnarchive: (Int) -> Unit,
    val onDelete: (Int) -> Unit
)

/**
 * What is open over the list of boards.
 *
 * It is saved when the Activity is recreated, so that turning the device does not close it and lose what was typed.
 * That is why the boards go by their id and are looked up in the state.
 */
private sealed interface BoardListDialog : Serializable {
    data object New : BoardListDialog
    data object Pending : BoardListDialog
    data class Rename(val boardId: Int) : BoardListDialog
    data class Clone(val boardId: Int) : BoardListDialog
    data class Delete(val boardId: Int) : BoardListDialog
}

/**
 * The boards and the way in to the upcoming cards. On a tablet it is the pane on the left.
 *
 * @param pendingCount of the whole Deck, while the one of an open board only has its lists and its cards.
 * @param open what is beside it, to mark it in the list.
 * @param isExpanded there is something beside it.
 */
@Composable
fun BoardListPaneContent(
    state: DeckUiState,
    actions: BoardListActions,
    pendingCount: Int,
    pendingItems: List<PendingSyncOperation>,
    open: DeckDetail?,
    isExpanded: Boolean,
    onBackClick: () -> Unit
) {
    var dialog by rememberSaveable { mutableStateOf<BoardListDialog?>(null) }

    AppPane(
        bar = { BoardListBar(pendingCount, isExpanded, onBackClick, onOpen = { dialog = it }) },
        isUnderSystemBar = true,
        // Without boards it is said in place of the list, and stays.
        snackbar = rememberErrorSnackbar(state.error.takeIf { state.boards.isNotEmpty() }, actions.onErrorShown),
        floatingButton = {
            if (!isExpanded) {
                AppCreateFab(
                    contentDescription = stringResource(R.string.deck_add_board),
                    onClick = { dialog = BoardListDialog.New }
                )
            }
        }
    ) { room ->
        BoardListContent(
            state = state,
            actions = actions,
            boardsToUpload = remember(pendingItems) { pendingItems.boardIds },
            open = open,
            onCreateBoard = { dialog = BoardListDialog.New },
            onMenuAction = { board, action ->
                when (action) {
                    BoardMenuAction.Details -> actions.onBoardClick(board.id)
                    BoardMenuAction.ShowDetails -> actions.onBoardDetailsClick(board.id)
                    BoardMenuAction.Edit -> dialog = BoardListDialog.Rename(board.id)
                    BoardMenuAction.Clone -> dialog = BoardListDialog.Clone(board.id)
                    BoardMenuAction.Archive -> actions.boards.onArchive(board.id)
                    BoardMenuAction.Unarchive -> actions.boards.onUnarchive(board.id)
                    BoardMenuAction.Delete -> dialog = BoardListDialog.Delete(board.id)
                }
            },
            topPadding = room.calculateTopPadding(),
            // On a phone, room for the FAB.
            bottomPadding = room.calculateBottomPadding() + if (isExpanded) 0.dp else 88.dp
        )
    }
    BoardListDialogs(dialog, state, pendingItems, actions, onDismiss = { dialog = null })
}

@Composable
private fun BoardListBar(
    pendingCount: Int,
    isExpanded: Boolean,
    onBackClick: () -> Unit,
    onOpen: (BoardListDialog) -> Unit
) {
    AppPaneBar(
        title = stringResource(R.string.deck_boards),
        onBackClick = onBackClick,
        actions = {
            // Also on a tablet, where the board pane leaves this button to the list. This counter
            // covers the whole app; the one of the board only has the lists and cards of the open one
            // (`observePendingSyncCountForBoard`), so it would hide a board renamed or deleted
            // offline, or a label.
            if (pendingCount > 0) {
                TopBarButton(
                    icon = Icons.Outlined.CloudSync,
                    contentDescription = stringResource(R.string.deck_pending_sync),
                    onClick = { onOpen(BoardListDialog.Pending) },
                    count = pendingCount
                )
            }
            // On the phone this is a FAB; on a tablet the FAB would fall INSIDE the list pane, covering
            // rows, and there is plenty of room up here.
            if (isExpanded) {
                TopBarButton(
                    icon = Icons.Outlined.Add,
                    contentDescription = stringResource(R.string.deck_add_board),
                    onClick = { onOpen(BoardListDialog.New) }
                )
            }
        }
    )
}

@Composable
private fun BoardListDialogs(
    dialog: BoardListDialog?,
    state: DeckUiState,
    pendingItems: List<PendingSyncOperation>,
    actions: BoardListActions,
    onDismiss: () -> Unit
) {
    val board = { id: Int -> state.boards.find { it.id == id } }
    when (dialog) {
        null -> Unit
        BoardListDialog.New -> CreateBoardDialog(
            onDismiss = onDismiss,
            onCreate = { title, color ->
                actions.boards.onCreate(title, color)
                onDismiss()
            }
        )
        BoardListDialog.Pending -> PendingSyncSheet(pendingItems, actions.pending, onDismiss)
        is BoardListDialog.Rename -> board(dialog.boardId)?.let {
            RenameDialog(
                title = stringResource(R.string.deck_edit_board_title),
                label = stringResource(R.string.deck_board_title),
                currentName = it.title,
                onDismiss = onDismiss,
                onConfirm = { title ->
                    actions.boards.onRename(it.id, title)
                    onDismiss()
                }
            )
        }
        is BoardListDialog.Clone -> board(dialog.boardId)?.let {
            CloneBoardDialog(
                boardTitle = it.title,
                onDismiss = onDismiss,
                onClone = { options ->
                    actions.boards.onClone(it.id, options)
                    onDismiss()
                }
            )
        }
        is BoardListDialog.Delete -> board(dialog.boardId)?.let {
            DeleteWithContentsDialog(
                title = stringResource(R.string.deck_delete_board_title_case),
                // The server keeps a deleted board for a while (`deletedAt`), but neither the app nor Deck in
                // the browser has a place to bring it back from, so nothing is promised here.
                text = stringResource(R.string.deck_delete_with_all_its_lists_and_cards_for_a, it.title),
                onDismiss = onDismiss,
                onConfirm = {
                    actions.boards.onDelete(it.id)
                    onDismiss()
                }
            )
        }
    }
}

private val previewActions = BoardListActions(
    onQueryChange = {},
    onToggleArchived = {},
    onRefresh = {},
    onErrorShown = {},
    onBoardClick = {},
    onBoardDetailsClick = {},
    onUpcomingClick = {},
    boards = BoardEditActions(
        onCreate = { _, _ -> },
        onRename = { _, _ -> },
        onClone = { _, _ -> },
        onArchive = {},
        onUnarchive = {},
        onDelete = {}
    ),
    pending = PendingSyncActions(onSyncAll = {}, onDiscard = {})
)

@Composable
private fun PanePreview(state: DeckUiState, isExpanded: Boolean = false) {
    AppTheme {
        BoardListPaneContent(
            state = state,
            actions = previewActions,
            pendingCount = DeckPreviewData.pendingItems.size,
            pendingItems = DeckPreviewData.pendingItems,
            open = DeckDetail.Upcoming.takeIf { isExpanded },
            isExpanded = isExpanded,
            onBackClick = {}
        )
    }
}

private val filled = DeckUiState(boards = listOf(DeckPreviewData.sampleBoard, DeckPreviewData.sampleBoardArchived))

@ThemePreviews
@Composable
private fun BoardListPreview() = PanePreview(filled)

@ThemePreviews
@Composable
private fun BoardListOnTabletPreview() = PanePreview(filled.copy(showArchived = true), isExpanded = true)

@ThemePreviews
@Composable
private fun BoardListWithoutMatchesPreview() = PanePreview(filled.copy(searchQuery = "holidays"))

@ThemePreviews
@Composable
private fun BoardListEmptyPreview() = PanePreview(DeckUiState())

@ThemePreviews
@Composable
private fun BoardListErrorPreview() = PanePreview(DeckUiState(error = UiMessage.BOARDS_NOT_SYNCED.text()))

@ThemePreviews
@Composable
private fun BoardListLoadingPreview() = PanePreview(DeckUiState(isLoading = true))

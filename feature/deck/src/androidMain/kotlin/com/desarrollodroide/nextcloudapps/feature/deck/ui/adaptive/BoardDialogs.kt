package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.BoardFilterActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.FilterPanel
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.AddCardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.AddStackDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CardDialogActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CardDialogs
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.DeleteWithContentsDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.PendingSyncActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.PendingSyncSheet
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.RenameDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.ReorderStacksSheet
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.BoardUiState
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import java.io.Serializable

/**
 * What is open over the board.
 *
 * It is saved when the Activity is recreated, so that turning the device does not close it and lose what was typed.
 * That is why the lists go by their id and are looked up in the state.
 */
sealed interface BoardDialog : Serializable {
    data object Filters : BoardDialog
    data object Pending : BoardDialog
    data object ReorderLists : BoardDialog
    data object NewList : BoardDialog
    data class NewCard(val stackId: Int) : BoardDialog
    data class RenameList(val stackId: Int) : BoardDialog
    data class DeleteList(val stackId: Int) : BoardDialog
    data class OfCard(val dialog: CardDialog) : BoardDialog
}

/** @param onClearFilters all of them, and what is typed in the search. */
@Composable
internal fun BoardDialogs(
    dialog: BoardDialog?,
    boardId: Int,
    state: BoardUiState,
    pendingItems: List<PendingSyncOperation>,
    viewModel: BoardContentViewModel,
    onClearFilters: () -> Unit,
    onDismiss: () -> Unit
) {
    when (dialog) {
        null -> Unit
        BoardDialog.Filters -> FilterPanel(state, filterActions(viewModel, onClearFilters), onDismiss)
        BoardDialog.Pending -> PendingSyncSheet(
            items = pendingItems,
            actions = PendingSyncActions(
                onSyncAll = viewModel::syncAll,
                onDiscard = viewModel::discardPendingOperation
            ),
            onDismiss = onDismiss
        )
        BoardDialog.ReorderLists -> ReorderStacksSheet(
            // The whole board, not just what the search lets you see.
            stacks = state.allStacks,
            onDismiss = onDismiss,
            onReorderStacks = viewModel::reorderStacks
        )
        BoardDialog.NewList -> if (state.board != null) {
            AddStackDialog(
                onDismiss = onDismiss,
                onAdd = { title ->
                    viewModel.createStack(title)
                    onDismiss()
                }
            )
        }
        is BoardDialog.NewCard -> state.stack(dialog.stackId)?.let { stack ->
            AddCardDialog(
                stackTitle = stack.title,
                onDismiss = onDismiss,
                onAdd = { title, description ->
                    viewModel.createCard(stack.id, title, description)
                    onDismiss()
                }
            )
        }
        is BoardDialog.RenameList -> state.stack(dialog.stackId)?.let { stack ->
            RenameDialog(
                title = stringResource(R.string.deck_rename_list),
                label = stringResource(R.string.deck_list_title),
                currentName = stack.title,
                onDismiss = onDismiss,
                onConfirm = { title ->
                    viewModel.renameStack(stack.id, title)
                    onDismiss()
                }
            )
        }
        is BoardDialog.DeleteList -> state.stack(dialog.stackId)?.let { stack ->
            DeleteWithContentsDialog(
                title = stringResource(R.string.deck_delete_list_title_case),
                text = stringResource(R.string.deck_are_you_sure_you_want_to_permanently_delete, stack.title),
                onDismiss = onDismiss,
                onConfirm = {
                    viewModel.deleteStack(stack.id)
                    onDismiss()
                }
            )
        }
        is BoardDialog.OfCard -> state.card(dialog.dialog.cardId)?.let { card ->
            CardDialogs(dialog.dialog.kind, card, boardId, cardDialogActions(viewModel), onDismiss)
        }
    }
}

private fun BoardUiState.stack(id: Int): Stack? = stacks.find { it.id == id }

private fun BoardUiState.card(id: Int) = stacks.firstNotNullOfOrNull { stack -> stack.cards.find { it.id == id } }

@Composable
private fun filterActions(viewModel: BoardContentViewModel, onClear: () -> Unit) = BoardFilterActions(
    onToggleTag = viewModel::toggleTagFilter,
    onToggleUser = viewModel::toggleUserFilter,
    onStatusChange = viewModel::setStatusFilter,
    onDueDateChange = viewModel::setDueDateFilter,
    onClear = onClear
)

@Composable
private fun cardDialogActions(viewModel: BoardContentViewModel) = CardDialogActions(
    onRename = viewModel::updateCardTitle,
    onMove = { card, boardId, stackId -> viewModel.moveCardToBoard(card, card.stackId, boardId, stackId) },
    onCopy = viewModel::copyCardToBoard,
    onDelete = { card -> viewModel.deleteCard(card.id, card.stackId) },
    observeBoards = viewModel::getAvailableBoards,
    loadStacks = viewModel::getStacksForBoard
)

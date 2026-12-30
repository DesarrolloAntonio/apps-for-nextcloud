package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConfirmDeleteDialog
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import java.io.Serializable
import kotlinx.coroutines.flow.Flow

/** The longest title that the server takes. */
internal const val CARD_TITLE_MAX_LENGTH = 255

/**
 * What is open about a card from its menu, on the board and in the upcoming cards.
 *
 * It is saved when the Activity is recreated, so that turning the device does not close it and lose what was typed.
 * That is why the card goes by its id and is looked up in the state.
 */
data class CardDialog(val kind: Kind, val cardId: Int) : Serializable {
    enum class Kind { RENAME, MOVE_OR_COPY, DELETE }
}

/** What the dialogs of a card do when they are confirmed. */
data class CardDialogActions(
    val onRename: (Card, String) -> Unit,
    val onMove: (card: Card, boardId: Int, stackId: Int) -> Unit,
    val onCopy: (card: Card, boardId: Int, stackId: Int) -> Unit,
    val onDelete: (Card) -> Unit,
    /** The boards that it can be moved to. */
    val observeBoards: () -> Flow<List<Board>>,
    /** The lists of the one that has been chosen. */
    val loadStacks: suspend (boardId: Int) -> List<Stack>
)

/** @param boardId the one the card is in. Null while it is not known. */
@Composable
fun CardDialogs(
    kind: CardDialog.Kind,
    card: Card,
    boardId: Int?,
    actions: CardDialogActions,
    onDismiss: () -> Unit
) {
    when (kind) {
        CardDialog.Kind.RENAME -> RenameDialog(
            title = stringResource(R.string.deck_edit_card_title),
            label = stringResource(R.string.deck_card_title),
            currentName = card.title,
            onDismiss = onDismiss,
            onConfirm = { title ->
                actions.onRename(card, title)
                onDismiss()
            },
            maxLength = CARD_TITLE_MAX_LENGTH
        )
        CardDialog.Kind.MOVE_OR_COPY -> {
            val boards by remember(card.id) { actions.observeBoards() }
                .collectAsStateWithLifecycle(initialValue = emptyList())
            MoveCopyCardDialog(
                currentBoardId = boardId,
                boards = boards,
                loadStacks = actions.loadStacks,
                onDismiss = onDismiss,
                onMove = { targetBoardId, stackId ->
                    actions.onMove(card, targetBoardId, stackId)
                    onDismiss()
                },
                onCopy = { targetBoardId, stackId ->
                    actions.onCopy(card, targetBoardId, stackId)
                    onDismiss()
                }
            )
        }
        CardDialog.Kind.DELETE -> ConfirmDeleteDialog(
            title = stringResource(R.string.deck_delete_card),
            text = stringResource(R.string.deck_delete_this_cant_be_undone, card.title),
            icon = null,
            onDismiss = onDismiss,
            onConfirm = {
                actions.onDelete(card)
                onDismiss()
            }
        )
    }
}

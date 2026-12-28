package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarDuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.CardActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.CardCommentActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.CardDetailsState
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.CardFileActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.BoardUiState
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.canEditCards
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.isDone
import com.desarrollodroide.nextcloudapps.feature.deck.utils.readClipboardImage
import com.desarrollodroide.nextcloudapps.feature.deck.utils.readPickedFile
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.CardDetailsViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.deck.Card

/**
 * An open card, with its ViewModels.
 *
 * @param boardId the board it is in, which may still be on its way: the upcoming cards open the ones of any board.
 * @param owner who keeps what is loaded of the card. Not the destination of the card: turning a phone can put the board
 *   beside its list, and then the navigation inside the pane starts again.
 */
@Composable
fun CardDetailsRoute(
    openedCardId: Int,
    boardId: Int,
    board: BoardContentViewModel,
    owner: ViewModelStoreOwner,
    onBackClick: () -> Unit
) {
    // Not the one that looks at the lifecycle. The system picker takes this screen out of sight, and a board that
    // nobody looks at for a while is read again from scratch on coming back: for an instant there would be no card, and
    // with it would go what was being typed.
    val boardState by board.uiState.collectAsState()
    val card = board.getCardById(openedCardId)
    if (card == null) {
        MissingCardContent(isOpening = boardState.isOpening(boardId), onBackClick = onBackClick)
        return
    }

    val viewModel: CardDetailsViewModel = viewModel(viewModelStoreOwner = owner, key = "card-$openedCardId") {
        CardDetailsViewModel(openedCardId, boardId, board, createSavedStateHandle())
    }
    ToastFailure(viewModel)
    val description = rememberDescription(card, board)
    CardDetailsPaneContent(
        state = cardState(card, description.value, boardState, board, viewModel),
        actions = cardActions(description, board, viewModel),
        snackbar = rememberErrorSnackbar(boardState.error, onShown = board::clearError, SnackbarDuration.Long),
        onBackClick = onBackClick
    )
}

/**
 * Whether the cards of the board are still to come: until then, a card that is not there is not gone.
 *
 * What there is may be of the board that was open before.
 */
internal fun BoardUiState.isOpening(boardId: Int): Boolean =
    !stacksReady || (board != null && board.id != boardId) || allStacks.any { it.boardId != boardId }

/**
 * The description, ahead of what is saved.
 *
 * Ticking several tasks in a row sends several writes. While there is one in flight, what arrives is the echo of an
 * earlier one, without the last ticks.
 */
@Composable
private fun rememberDescription(card: Card, board: BoardContentViewModel): MutableState<String> {
    val isSaving by board.isSavingCard.collectAsStateWithLifecycle()
    val description = remember { mutableStateOf(card.description.orEmpty()) }
    LaunchedEffect(card.description, isSaving) {
        if (!isSaving) description.value = card.description.orEmpty()
    }
    return description
}

@Composable
private fun cardState(
    card: Card,
    description: String,
    boardState: BoardUiState,
    board: BoardContentViewModel,
    viewModel: CardDetailsViewModel
): CardDetailsState {
    val isSavingCard by board.isSavingCard.collectAsStateWithLifecycle()
    val isSendingComment by viewModel.isSendingComment.collectAsStateWithLifecycle()
    val isUploading by viewModel.isUploading.collectAsStateWithLifecycle()
    val files by viewModel.files.collectAsStateWithLifecycle()
    val comments by viewModel.comments.collectAsStateWithLifecycle()
    val activity by viewModel.activity.collectAsStateWithLifecycle()
    return CardDetailsState(
        card = card,
        description = description,
        boardTitle = boardState.board?.title,
        stackTitle = boardState.allStacks.firstOrNull { it.id == card.stackId }?.title,
        availableLabels = boardState.board?.labels.orEmpty(),
        availableUsers = board.getAvailableBoardUsers(),
        canEdit = boardState.board?.permissions?.canEditCards ?: true,
        // For the user it is the same wait, whatever it is that is being saved.
        isSaving = isSavingCard || isSendingComment || isUploading,
        files = files,
        isUploading = isUploading,
        canPasteImage = rememberClipboardHasImage(),
        comments = comments,
        commentDraft = viewModel.draft,
        activity = activity
    )
}

@Composable
private fun cardActions(
    description: MutableState<String>,
    board: BoardContentViewModel,
    viewModel: CardDetailsViewModel
) = CardActions(
    onTitleChange = board::updateCardTitle,
    onDescriptionChange = { card, text ->
        description.value = text
        board.updateCardDescription(card.id, card.stackId, text)
    },
    onToggleDone = { board.toggleCardDone(it.id, it.stackId, it.isDone) },
    onArchive = { board.archiveCard(it.id, it.stackId) },
    onUnarchive = { board.unarchiveCard(it.id, it.stackId) },
    onToggleLabel = { card, label ->
        if (card.labels.orEmpty().any { it.id == label.id }) {
            board.removeLabelFromCard(card.stackId, card.id, label.id)
        } else {
            board.assignLabelToCard(card.stackId, card.id, label.id)
        }
    },
    onToggleAssignee = { card, user ->
        if (card.assignedUsers.orEmpty().any { it.participant.uid == user.uid }) {
            board.unassignUserFromCard(card.id, card.stackId, user.uid)
        } else {
            board.assignUserToCard(card.id, card.stackId, user)
        }
    },
    onDueDateChange = { card, date -> board.updateCardDueDate(card.id, card.stackId, date) },
    onStartDateChange = { card, date -> board.updateCardStartDate(card.id, card.stackId, date) },
    onColorChange = board::setCardColor,
    files = fileActions(viewModel),
    comments = CardCommentActions(
        onOpen = viewModel::openComments,
        onDraftChange = viewModel::changeDraft,
        onSend = viewModel::sendComment,
        onDelete = viewModel::deleteComment
    ),
    onOpenActivity = viewModel::openActivity
)

/** A file comes from the picker of the system or, if it is an image, from the clipboard. */
@Composable
private fun fileActions(viewModel: CardDetailsViewModel): CardFileActions {
    // It is read when the screen may no longer be there.
    val context = LocalContext.current.applicationContext
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) viewModel.upload { readPickedFile(context, uri) }
    }
    return CardFileActions(
        onOpen = viewModel::openFiles,
        onAdd = { picker.launch("*/*") },
        onPaste = { viewModel.upload { readClipboardImage(context) } },
        onDelete = viewModel::deleteFile
    )
}

/** The failures of what does not go through the state of the board: the comments and the files. */
@Composable
private fun ToastFailure(viewModel: CardDetailsViewModel) {
    val failure by viewModel.failure.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    LaunchedEffect(failure) {
        failure?.let {
            val message = it.reason?.asString(resources) ?: resources.getString(it.what)
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            viewModel.clearFailure()
        }
    }
}

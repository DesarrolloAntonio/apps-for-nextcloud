package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.CardDetailHero
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.CardDetailsContent
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.model.text.uiText
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * Card details pane content for the detail pane in the adaptive layout.
 * Shows the card's details with all editing functionality.
 *
 * @param openedCardId The ID of the card to display
 * @param viewModel ViewModel for board content
 * @param onBackClick Callback when back is pressed
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardDetailsPaneContent(
    openedCardId: Int,
    viewModel: BoardContentViewModel,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    // If a write is in flight, the header shows it: tapping a label and seeing nothing for seconds
    // is indistinguishable from the app having hung.
    val isSavingCard by viewModel.isSavingCard.collectAsState()
    val card = viewModel.getCardById(openedCardId)
    val canEdit = uiState.board?.permissions?.let { it.edit || it.manage } ?: true
    val availableLabels = uiState.board?.labels ?: emptyList()
    val availableUsers = viewModel.getAvailableBoardUsers()
    val coroutineScope = rememberCoroutineScope()

    // Session for image loading
    val sessionUseCase: SessionUseCase = koinInject()
    val sessionInfo = remember { sessionUseCase.currentSessionInfo() }
    val authHeader = remember { sessionInfo?.authHeader.orEmpty() }
    val serverUrl = sessionInfo?.baseUrl.orEmpty()

    // Activity state
    var activities by remember { mutableStateOf<List<Activity>>(emptyList()) }
    var isLoadingActivity by remember { mutableStateOf(false) }
    var activityLoadFailed by remember { mutableStateOf(false) }

    // Comments state
    var comments by remember { mutableStateOf<List<Comment>>(emptyList()) }
    var isLoadingComments by remember { mutableStateOf(false) }
    var commentsLoadFailed by remember { mutableStateOf(false) }

    // Attachments state
    var attachments by remember { mutableStateOf<List<Attachment>>(emptyList()) }
    var isLoadingAttachments by remember { mutableStateOf(false) }
    var attachmentsLoadFailed by remember { mutableStateOf(false) }

    // Attach a file, from the clipboard or from the system picker.
    val context = LocalContext.current
    val clipboardHasImage = rememberClipboardHasImage()
    var isUploadingAttachment by remember { mutableStateOf(false) }
    // Comments are not among the writes the ViewModel counts, so theirs are counted here and added to the card's: for
    // the user it is the same wait and deserves the same notice.
    var commentWrites by remember { mutableIntStateOf(0) }
    // The failures of what does not go through the state of the ViewModel: comments and attachments.
    var failure by remember { mutableStateOf<String?>(null) }

    if (card == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(stringResource(R.string.deck_card_not_found))
        }
        return
    }
    // Not the one it was opened with: a card created offline changes its id when it is uploaded.
    val cardId = card.id

    // Upload a file as an attachment. Shared between the clipboard and the system picker because
    // the only difference between the two is where the bytes come from.
    val resources = LocalResources.current
    val uploadAttachment: (PickedFile?) -> Unit = { picked ->
        if (picked == null) {
            failure = resources.getString(R.string.deck_couldnt_read_that_file)
        } else {
            isUploadingAttachment = true
            coroutineScope.launch {
                viewModel.uploadAttachment(cardId, card.stackId, picked.fileName, picked.bytes)
                    .onSuccess { attachments = attachments + it }
                    .onFailure { failure = it.uiText()?.asString(resources) ?: resources.getString(R.string.deck_upload_failed) }
                isUploadingAttachment = false
            }
        }
    }

    val pickFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) uploadAttachment(readPickedFile(context, uri))
    }

    failure?.let { message ->
        LaunchedEffect(message) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            failure = null
        }
    }

    // Ticking several tasks in a row sends several writes. While there is one in flight, what arrives is the echo of
    // an earlier one, without the last ticks.
    var description by remember { mutableStateOf(card.description.orEmpty()) }
    LaunchedEffect(card.description, isSavingCard) {
        if (!isSavingCard) description = card.description.orEmpty()
    }
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val snackbarHostState = remember { SnackbarHostState() }
        LaunchedEffect(uiState.error) {
            uiState.error?.let { message ->
                snackbarHostState.showSnackbar(message = message.asString(resources), duration = SnackbarDuration.Long)
                viewModel.clearError()
            }
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            // Only the BOTTOM gap. The top is handled by the header itself, which goes under the status
            // bar on purpose so its color reaches the screen edge; if the Scaffold reserved it too there
            // would be two gaps and the header would float with a strip of background above it.
            contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom),
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                SelectionContainer {
                    CardDetailsContent(
                        card = card,
                        availableLabels = availableLabels,
                        availableUsers = availableUsers,
                        activities = activities,
                        isLoadingActivity = isLoadingActivity,
                        activityLoadFailed = activityLoadFailed,
                        comments = comments,
                        isLoadingComments = isLoadingComments,
                        commentsLoadFailed = commentsLoadFailed,
                        attachments = attachments,
                        isLoadingAttachments = isLoadingAttachments,
                        attachmentsLoadFailed = attachmentsLoadFailed,
                        serverUrl = serverUrl,
                        authHeader = authHeader,
                        currentUserId = sessionInfo?.username.orEmpty(),
                        readOnly = !canEdit,
                        description = description,
                        onDescriptionChange = { newDescription ->
                            description = newDescription
                            viewModel.updateCardDescription(cardId, card.stackId, newDescription)
                        },
                        onMarkAsDone = {
                            val isDone = !card.done.isNullOrEmpty()
                            viewModel.toggleCardDone(cardId, card.stackId, isDone)
                        },
                        onArchiveCard = {
                            viewModel.archiveCard(cardId, card.stackId)
                        },
                        onUnarchiveCard = {
                            viewModel.unarchiveCard(cardId, card.stackId)
                        },
                        onToggleLabel = { label ->
                            val cardLabels = card.labels ?: emptyList()
                            val isAssigned = cardLabels.any { it.id == label.id }
                            if (isAssigned) {
                                viewModel.removeLabelFromCard(card.stackId, cardId, label.id)
                            } else {
                                viewModel.assignLabelToCard(card.stackId, cardId, label.id)
                            }
                        },
                        onAssignUser = { user ->
                            viewModel.assignUserToCard(cardId, card.stackId, user)
                        },
                        onUnassignUser = { userId ->
                            viewModel.unassignUserFromCard(cardId, card.stackId, userId)
                        },
                        onDueDateChange = { dueDate ->
                            viewModel.updateCardDueDate(cardId, card.stackId, dueDate)
                        },
                        onStartDateChange = { startDate ->
                            viewModel.updateCardStartDate(cardId, card.stackId, startDate)
                        },
                        onColorChange = { colorHex ->
                            viewModel.setCardColor(card, colorHex)
                        },
                        onAddAttachment = { pickFileLauncher.launch("*/*") },
                        onPasteImage = { uploadAttachment(readClipboardImage(context)) },
                        canPasteImage = clipboardHasImage,
                        isUploadingAttachment = isUploadingAttachment,
                        hero = {
                            CardDetailHero(
                                card = card,
                                onTitleChange = { viewModel.updateCardTitle(card, it) },
                                // The same as the system Back: it asks first if the description is half-written.
                                onBack = { backDispatcher?.onBackPressed() ?: onBackClick() },
                                isSaving = isSavingCard || commentWrites > 0 ||
                                    isUploadingAttachment,
                                // The "board > list" breadcrumb. On a tablet both panes are visible and the board is
                                // right there, but the list is NOT: the card does not say which stack it comes from
                                // unless it is drawn here.
                                boardTitle = uiState.board?.title,
                                stackTitle = uiState.stacks
                                    .firstOrNull { it.id == card.stackId }?.title,
                                readOnly = card.archived || !canEdit
                            )
                        },
                        onDeleteAttachment = { attachmentId ->
                            // The type goes in the PATH in API v1.1, so it has to be passed.
                            val attachmentType = attachments.find { it.id == attachmentId }?.type
                                ?: "deck_file"
                            coroutineScope.launch {
                                viewModel.deleteAttachment(cardId, card.stackId, attachmentId, attachmentType)
                                    .onSuccess { attachments = attachments.filter { it.id != attachmentId } }
                                    .onFailure { failure = it.uiText()?.asString(resources) ?: resources.getString(R.string.deck_couldnt_delete_the_attachment) }
                            }
                        },
                        onAddComment = { message, parentId ->
                            commentWrites++
                            try {
                                viewModel.createComment(cardId, message, parentId)
                                    .onSuccess { comments = listOf(it) + comments }
                                    .onFailure { failure = it.uiText()?.asString(resources) ?: resources.getString(R.string.deck_couldnt_add_the_comment) }
                                    .isSuccess
                            } finally {
                                commentWrites--
                            }
                        },
                        onDeleteComment = { commentId ->
                            coroutineScope.launch {
                                commentWrites++
                                try {
                                    viewModel.deleteComment(cardId, commentId)
                                        .onSuccess { comments = comments.filter { it.id != commentId } }
                                        .onFailure { failure = it.uiText()?.asString(resources) ?: resources.getString(R.string.deck_couldnt_delete_the_comment) }
                                } finally {
                                    commentWrites--
                                }
                            }
                        },
                        onLoadActivity = {
                            // Reloaded every time the tab is opened (no spinner if there is already
                            // something to show), so what another device adds shows up without reopening
                            // the card, and a failure is reported instead of looking like "nothing yet".
                            if (!isLoadingActivity) {
                                isLoadingActivity = activities.isEmpty()
                                coroutineScope.launch {
                                    viewModel.getCardActivity(cardId)
                                        .onSuccess { activities = it; activityLoadFailed = false }
                                        .onFailure { activityLoadFailed = true }
                                    isLoadingActivity = false
                                }
                            }
                        },
                        onLoadComments = {
                            // Reloaded every time the tab is opened (no spinner if there is already
                            // something to show), so what another device adds shows up without reopening
                            // the card, and a failure is reported instead of looking like "nothing yet".
                            if (!isLoadingComments) {
                                isLoadingComments = comments.isEmpty()
                                coroutineScope.launch {
                                    viewModel.getComments(cardId)
                                        .onSuccess { comments = it; commentsLoadFailed = false }
                                        .onFailure { commentsLoadFailed = true }
                                    isLoadingComments = false
                                }
                            }
                        },
                        onLoadAttachments = {
                            // Reloaded every time the tab is opened (no spinner if there is already
                            // something to show), so what another device adds shows up without reopening
                            // the card, and a failure is reported instead of looking like "nothing yet".
                            if (!isLoadingAttachments) {
                                isLoadingAttachments = attachments.isEmpty()
                                coroutineScope.launch {
                                    viewModel.getAttachments(cardId, card.stackId)
                                        .onSuccess { attachments = it; attachmentsLoadFailed = false }
                                        .onFailure { attachmentsLoadFailed = true }
                                    isLoadingAttachments = false
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.CardDetailHero
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.CardDetailsContent
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * Card details pane content for the detail pane in the adaptive layout.
 * Shows the card's details with all editing functionality.
 *
 * @param cardId The ID of the card to display
 * @param viewModel ViewModel for board content
 * @param onBackClick Callback when back is pressed
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardDetailsPaneContent(
    cardId: Int,
    viewModel: BoardContentViewModel,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    // If a write is in flight, the header shows it: tapping a label and seeing nothing for seconds
    // is indistinguishable from the app having hung.
    val isSavingCard by viewModel.isSavingCard.collectAsState()
    val card = viewModel.getCardById(cardId)
    val availableLabels = uiState.board?.labels ?: emptyList()
    val availableUsers = viewModel.getAvailableBoardUsers()
    val coroutineScope = rememberCoroutineScope()

    // Session for image loading
    val sessionUseCase: SessionUseCase = koinInject()
    val sessionInfo = remember { sessionUseCase.currentSessionInfo() }
    val authHeader = remember { sessionInfo?.authHeader.orEmpty() }
    val serverUrl = sessionInfo?.baseUrl.orEmpty()
    val boardId = uiState.board?.id ?: 0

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

    // Attach from the clipboard (and, since the upload path is the same, wire up the "Add
    // attachment" button, which had always been a TODO).
    val context = LocalContext.current
    val clipboardHasImage = rememberClipboardHasImage()
    var isUploadingAttachment by remember { mutableStateOf(false) }
    // Comments do not go through the ViewModel, so their in-flight count is kept here and added to
    // the card's: for the user it is the same wait and deserves the same notice.
    var commentWrites by remember { mutableIntStateOf(0) }
    var attachmentError by remember { mutableStateOf<String?>(null) }

    if (card == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text("Card not found")
        }
        return
    }

    // Upload a file as an attachment. Shared between the clipboard and the system picker because
    // the only difference between the two is where the bytes come from.
    val uploadAttachment: (PickedFile?) -> Unit = { picked ->
        if (picked == null) {
            attachmentError = "Couldn't read that file"
        } else {
            isUploadingAttachment = true
            coroutineScope.launch {
                viewModel.uploadAttachment(cardId, card.stackId, picked.fileName, picked.bytes)
                    .onSuccess { attachments = attachments + it }
                    .onFailure { attachmentError = it.message ?: "Upload failed" }
                isUploadingAttachment = false
            }
        }
    }

    val pickFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) uploadAttachment(readPickedFile(context, uri))
    }

    attachmentError?.let { message ->
        LaunchedEffect(message) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            attachmentError = null
        }
    }

    // State for description and title
    var description by remember(card.description) { mutableStateOf(card.description ?: "") }
    var title by remember(card.title) { mutableStateOf(card.title) }
    val isArchived = card.archived

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Background gradient
        // No `GradientBackground()`: the gradient painted the page pale pink at the top and peach at
        // the bottom, and with the terracotta palette that added to the surface tint: two tints on top
        // of each other. The canvas paints a flat `surface`. (Removed from News for the same reason:
        // "to avoid double-tinting".)

        // This pane had no `SnackbarHost`, so detail errors (labels that cannot be set, a 4xx on save,
        // a title that is too long) were not seen: they showed up late on returning to the board, or
        // never if another success set `error` to null on the way.
        val snackbarHostState = remember { SnackbarHostState() }
        LaunchedEffect(uiState.error) {
            uiState.error?.let { mensaje ->
                snackbarHostState.showSnackbar(message = mensaje, duration = SnackbarDuration.Long)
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
                        boardId = boardId,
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
                                title = title,
                                onTitleChange = {
                                    title = it
                                    viewModel.updateCardTitle(card, it)
                                },
                                onBack = onBackClick,
                                isSaving = isSavingCard || commentWrites > 0 ||
                                    isUploadingAttachment,
                                // The "board > list" breadcrumb. On a tablet both panes are visible and the board is
                                // right there, but the list is NOT: the card does not say which stack it comes from
                                // unless it is drawn here.
                                boardTitle = uiState.board?.title,
                                stackTitle = uiState.stacks
                                    .firstOrNull { it.id == card.stackId }?.title,
                                readOnly = isArchived
                            )
                        },
                        onDeleteAttachment = { attachmentId ->
                            // The type goes in the PATH in API v1.1, so it has to be passed.
                            val attachmentType = attachments.find { it.id == attachmentId }?.type
                                ?: "deck_file"
                            coroutineScope.launch {
                                viewModel.deleteAttachment(cardId, card.stackId, attachmentId, attachmentType)
                                    .onSuccess {
                                        attachments = attachments.filter { it.id != attachmentId }
                                    }
                            }
                        },
                        onAddComment = { message, parentId ->
                            coroutineScope.launch {
                                commentWrites++
                                try {
                                    viewModel.createComment(cardId, message, parentId)
                                        .onSuccess { newComment ->
                                            comments = listOf(newComment) + comments
                                        }
                                } finally {
                                    commentWrites--
                                }
                            }
                        },
                        onDeleteComment = { commentId ->
                            coroutineScope.launch {
                                commentWrites++
                                try {
                                    viewModel.deleteComment(cardId, commentId)
                                        .onSuccess {
                                            comments = comments.filter { it.id != commentId }
                                        }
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

package com.desarrollodroide.nextcloudapps.feature.deck.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalContext
import com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive.PickedFile
import com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive.readPickedFile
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

@Composable
fun CardDetailsScreen(
    cardId: Int,
    viewModel: BoardContentViewModel,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val isSavingCard by viewModel.isSavingCard.collectAsState()
    // Comments do not go through the ViewModel, so their in-flight count is kept here and added to
    // the card's: for the user it is the same wait and deserves the same notice.
    var commentWrites by remember { mutableIntStateOf(0) }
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

    if (card == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text("Card not found")
        }
        return
    }

    // Opened from Upcoming, "Add attachment" was a TODO and did nothing; the board pane already had
    // the upload. Same path here. And this screen had nowhere to show the ViewModel errors (the
    // pane was fixed separately): they are shown with a Toast.
    val context = LocalContext.current
    var isUploadingAttachment by remember { mutableStateOf(false) }
    var attachmentError by remember { mutableStateOf<String?>(null) }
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
    val pendingNotice = attachmentError ?: uiState.error
    LaunchedEffect(pendingNotice) {
        pendingNotice?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            attachmentError = null
            viewModel.clearError()
        }
    }

    // State for description
    var description by remember(card.description) { mutableStateOf(card.description ?: "") }
    var title by remember(card.title) { mutableStateOf(card.title) }
    val isArchived = card.archived

    // The "board > list" breadcrumb. The detail lives inside the board, so both titles are at hand
    // in the same `uiState`; the header accepted them from the start and nobody passed them.
    val stackTitle = uiState.stacks.firstOrNull { it.id == card.stackId }?.title

    CardDetailsScreenContent(
        card = card,
        title = title,
        isArchived = isArchived,
        boardTitle = uiState.board?.title,
        stackTitle = stackTitle,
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
        isSaving = isSavingCard || commentWrites > 0 || isUploadingAttachment,
        boardId = boardId,
        description = description,
        onBackClick = onBackClick,
        onTitleChange = { newTitle ->
            title = newTitle
            viewModel.updateCardTitle(card, newTitle)
        },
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
        onDeleteAttachment = { attachmentId ->
            coroutineScope.launch {
                viewModel.deleteAttachment(cardId, card.stackId, attachmentId)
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
            // Reloaded every time the tab is opened (no spinner if there is already something to show),
            // so what another device adds shows up without reopening the card, and a failure is reported
            // instead of looking like "nothing yet".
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
            // Reloaded every time the tab is opened (no spinner if there is already something to show),
            // so what another device adds shows up without reopening the card, and a failure is reported
            // instead of looking like "nothing yet".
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
            // Reloaded every time the tab is opened (no spinner if there is already something to show),
            // so what another device adds shows up without reopening the card, and a failure is reported
            // instead of looking like "nothing yet".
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

/**
 * Internal wrapper composable that provides the Scaffold with TopAppBar
 * and uses the reusable CardDetailsContent from the content package.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CardDetailsScreenContent(
    card: com.desarrollodroide.nextcloudapps.model.deck.Card,
    title: String,
    isArchived: Boolean,
    availableLabels: List<com.desarrollodroide.nextcloudapps.model.deck.Label>,
    availableUsers: List<com.desarrollodroide.nextcloudapps.model.deck.Owner>,
    activities: List<Activity>,
    isLoadingActivity: Boolean,
    activityLoadFailed: Boolean,
    comments: List<Comment>,
    isLoadingComments: Boolean,
    commentsLoadFailed: Boolean,
    attachments: List<Attachment>,
    isLoadingAttachments: Boolean,
    attachmentsLoadFailed: Boolean,
    serverUrl: String,
    authHeader: String,
    /** Who I am, so my comments show up as mine in the conversation. */
    currentUserId: String? = null,
    /** A card write is in flight against the server. */
    isSaving: Boolean = false,
    boardId: Int,
    /** The "Board > List" breadcrumb of the header. If null, the breadcrumb is not drawn. */
    boardTitle: String? = null,
    stackTitle: String? = null,
    description: String,
    onBackClick: () -> Unit,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onMarkAsDone: () -> Unit,
    onArchiveCard: () -> Unit,
    onUnarchiveCard: () -> Unit,
    onToggleLabel: (com.desarrollodroide.nextcloudapps.model.deck.Label) -> Unit,
    onAssignUser: (com.desarrollodroide.nextcloudapps.model.deck.Owner) -> Unit,
    onUnassignUser: (String) -> Unit,
    onDueDateChange: (String?) -> Unit,
    onStartDateChange: (String?) -> Unit,
    onColorChange: (String?) -> Unit,
    onAddAttachment: () -> Unit,
    onDeleteAttachment: (Int) -> Unit,
    onAddComment: (String, Int?) -> Unit,
    onDeleteComment: (Int) -> Unit,
    onLoadActivity: () -> Unit,
    onLoadComments: () -> Unit,
    onLoadAttachments: () -> Unit
) {
    var localTitle by remember(title) { mutableStateOf(title) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Background
        // No `GradientBackground()`: the gradient painted the page pale pink at the top and peach at
        // the bottom, and with the terracotta palette that added to the surface tint: two tints on top
        // of each other. The canvas paints a flat `surface`. (Removed from News for the same reason:
        // "to avoid double-tinting".)

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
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
                        currentUserId = currentUserId,
                        boardId = boardId,
                        description = description,
                        onDescriptionChange = onDescriptionChange,
                        onMarkAsDone = onMarkAsDone,
                        onArchiveCard = onArchiveCard,
                        onUnarchiveCard = onUnarchiveCard,
                        onToggleLabel = onToggleLabel,
                        onAssignUser = onAssignUser,
                        onUnassignUser = onUnassignUser,
                        onDueDateChange = onDueDateChange,
                        onStartDateChange = onStartDateChange,
                        onColorChange = onColorChange,
                        onAddAttachment = onAddAttachment,
                        onDeleteAttachment = onDeleteAttachment,
                        onAddComment = onAddComment,
                        onDeleteComment = onDeleteComment,
                        onLoadActivity = onLoadActivity,
                        onLoadComments = onLoadComments,
                        onLoadAttachments = onLoadAttachments,
                        hero = {
                            CardDetailHero(
                                card = card,
                                title = localTitle,
                                onTitleChange = {
                                    if (it.length <= 255) {
                                        localTitle = it
                                        onTitleChange(it)
                                    }
                                },
                                onBack = onBackClick,
                                isSaving = isSaving,
                                boardTitle = boardTitle,
                                stackTitle = stackTitle,
                                readOnly = isArchived
                            )
                        }
                    )
                }
            }
        }
    }
}

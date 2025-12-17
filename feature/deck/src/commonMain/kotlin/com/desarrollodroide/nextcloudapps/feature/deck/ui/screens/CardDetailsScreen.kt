package com.desarrollodroide.nextcloudapps.feature.deck.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.ActivityTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.AttachmentsTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.CommentsTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.DetailsTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.GradientBackground
import com.desarrollodroide.nextcloudapps.feature.ui.components.BottomGradientBackground
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun CardDetailsScreen(
    cardId: Int,
    viewModel: BoardContentViewModel,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val card = viewModel.getCardById(cardId)
    val availableLabels = uiState.board?.labels ?: emptyList()
    val availableUsers = viewModel.getAvailableBoardUsers()
    val coroutineScope = rememberCoroutineScope()

    // Network session for image loading
    val networkSession: NextcloudNetworkSession = koinInject()
    val sessionInfo = remember { networkSession.getSessionInfo() }
    val authHeader = remember { networkSession.getAuthHeader() }
    val serverUrl = sessionInfo.baseUrl
    val boardId = uiState.board?.id ?: 0

    // Activity state
    var activities by remember { mutableStateOf<List<Activity>>(emptyList()) }
    var isLoadingActivity by remember { mutableStateOf(false) }

    // Comments state
    var comments by remember { mutableStateOf<List<Comment>>(emptyList()) }
    var isLoadingComments by remember { mutableStateOf(false) }

    // Attachments state
    var attachments by remember { mutableStateOf<List<Attachment>>(emptyList()) }
    var isLoadingAttachments by remember { mutableStateOf(false) }

    if (card == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text("Card not found")
        }
        return
    }

    CardDetailsContent(
        card = card,
        availableLabels = availableLabels,
        availableUsers = availableUsers,
        activities = activities,
        isLoadingActivity = isLoadingActivity,
        comments = comments,
        isLoadingComments = isLoadingComments,
        attachments = attachments,
        isLoadingAttachments = isLoadingAttachments,
        serverUrl = serverUrl,
        authHeader = authHeader,
        boardId = boardId,
        onBackClick = onBackClick,
        onTitleChange = { /* TODO */ },
        onDescriptionChange = { /* TODO */ },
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
        onAddAttachment = { /* TODO: File picker */ },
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
                viewModel.createComment(cardId, message, parentId)
                    .onSuccess { newComment ->
                        comments = listOf(newComment) + comments
                    }
            }
        },
        onDeleteComment = { commentId ->
            coroutineScope.launch {
                viewModel.deleteComment(cardId, commentId)
                    .onSuccess {
                        comments = comments.filter { it.id != commentId }
                    }
            }
        },
        onLoadActivity = {
            if (activities.isEmpty() && !isLoadingActivity) {
                isLoadingActivity = true
                coroutineScope.launch {
                    viewModel.getCardActivity(cardId)
                        .onSuccess { activities = it }
                        .onFailure { /* Handle error silently */ }
                    isLoadingActivity = false
                }
            }
        },
        onLoadComments = {
            if (comments.isEmpty() && !isLoadingComments) {
                isLoadingComments = true
                coroutineScope.launch {
                    viewModel.getComments(cardId)
                        .onSuccess { comments = it }
                        .onFailure { /* Handle error silently */ }
                    isLoadingComments = false
                }
            }
        },
        onLoadAttachments = {
            if (attachments.isEmpty() && !isLoadingAttachments) {
                isLoadingAttachments = true
                coroutineScope.launch {
                    viewModel.getAttachments(cardId, card.stackId)
                        .onSuccess { attachments = it }
                        .onFailure { /* Handle error silently */ }
                    isLoadingAttachments = false
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CardDetailsContent(
    card: Card,
    availableLabels: List<Label>,
    availableUsers: List<Owner>,
    activities: List<Activity>,
    isLoadingActivity: Boolean,
    comments: List<Comment>,
    isLoadingComments: Boolean,
    attachments: List<Attachment>,
    isLoadingAttachments: Boolean,
    serverUrl: String,
    authHeader: String,
    boardId: Int,
    onBackClick: () -> Unit,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onMarkAsDone: () -> Unit,
    onArchiveCard: () -> Unit,
    onUnarchiveCard: () -> Unit,
    onToggleLabel: (Label) -> Unit,
    onAssignUser: (Owner) -> Unit,
    onUnassignUser: (String) -> Unit,
    onDueDateChange: (String?) -> Unit,
    onAddAttachment: () -> Unit,
    onDeleteAttachment: (Int) -> Unit,
    onAddComment: (String, Int?) -> Unit,
    onDeleteComment: (Int) -> Unit,
    onLoadActivity: () -> Unit,
    onLoadComments: () -> Unit,
    onLoadAttachments: () -> Unit
) {
    var selectedTabIndex by remember { mutableStateOf(0) }
    var title by remember { mutableStateOf(card.title) }
    var description by remember { mutableStateOf(card.description ?: "") }
    val isArchived = card.archived

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Background gradients - use larger height for better coverage with tabs
        GradientBackground(height = 500.dp)

        // Bottom gradient
        BottomGradientBackground(
            modifier = Modifier.align(Alignment.BottomCenter),
            height = 250.dp
        )

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        // Editable title (read-only if archived)
                        BasicTextField(
                            value = title,
                            onValueChange = {
                                if (!isArchived) {
                                    title = it
                                    onTitleChange(it)
                                }
                            },
                            textStyle = TextStyle(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            ),
                            singleLine = true,
                            readOnly = isArchived,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { /* TODO: More options */ }) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = "More",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
                    )
                )
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                // Modified and Created info
                Text(
                    text = "Modified ${DateUtils.formatTimestamp(card.lastModified)} · Created ${DateUtils.formatTimestamp(card.createdAt)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )

                // Tab Row with icons only
                TabRow(
                    selectedTabIndex = selectedTabIndex,
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ) {
                    Tab(
                        selected = selectedTabIndex == 0,
                        onClick = { selectedTabIndex = 0 },
                        icon = {
                            Icon(
                                Icons.Outlined.Home,
                                contentDescription = "Details",
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    )
                    Tab(
                        selected = selectedTabIndex == 1,
                        onClick = {
                            selectedTabIndex = 1
                            onLoadAttachments()
                        },
                        icon = {
                            Icon(
                                Icons.Outlined.AttachFile,
                                contentDescription = "Attachments",
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    )
                    Tab(
                        selected = selectedTabIndex == 2,
                        onClick = {
                            selectedTabIndex = 2
                            onLoadComments()
                        },
                        icon = {
                            Icon(
                                Icons.AutoMirrored.Outlined.Comment,
                                contentDescription = "Comments",
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    )
                    Tab(
                        selected = selectedTabIndex == 3,
                        onClick = {
                            selectedTabIndex = 3
                            onLoadActivity()
                        },
                        icon = {
                            Icon(
                                Icons.Outlined.Bolt,
                                contentDescription = "Activity",
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    )
                }

                // Tab Content
                when (selectedTabIndex) {
                    0 -> DetailsTabContent(
                        card = card,
                        availableLabels = availableLabels,
                        availableUsers = availableUsers,
                        description = description,
                        onDescriptionChange = {
                            description = it
                            onDescriptionChange(it)
                        },
                        onMarkAsDone = onMarkAsDone,
                        onArchiveCard = onArchiveCard,
                        onUnarchiveCard = onUnarchiveCard,
                        onToggleLabel = onToggleLabel,
                        onAssignUser = onAssignUser,
                        onUnassignUser = onUnassignUser,
                        onDueDateChange = onDueDateChange
                    )
                    1 -> AttachmentsTabContent(
                        attachments = attachments,
                        isLoading = isLoadingAttachments,
                        serverUrl = serverUrl,
                        authHeader = authHeader,
                        boardId = boardId,
                        cardId = card.id,
                        stackId = card.stackId,
                        onAddAttachment = onAddAttachment,
                        onDeleteAttachment = onDeleteAttachment
                    )
                    2 -> CommentsTabContent(
                        comments = comments,
                        isLoading = isLoadingComments,
                        onAddComment = onAddComment,
                        onDeleteComment = onDeleteComment
                    )
                    3 -> ActivityTabContent(
                        activities = activities,
                        isLoading = isLoadingActivity
                    )
                }
            }
        }
    }
}

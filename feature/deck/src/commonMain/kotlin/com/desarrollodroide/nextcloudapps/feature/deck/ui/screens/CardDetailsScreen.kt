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
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner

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
        onBackClick = onBackClick,
        onTitleChange = { /* TODO */ },
        onDescriptionChange = { /* TODO */ },
        onMarkAsDone = { /* TODO */ },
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
        onAddAttachment = { /* TODO */ },
        onAddComment = { /* TODO */ }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CardDetailsContent(
    card: Card,
    availableLabels: List<Label>,
    availableUsers: List<Owner>,
    onBackClick: () -> Unit,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onMarkAsDone: () -> Unit,
    onToggleLabel: (Label) -> Unit,
    onAssignUser: (Owner) -> Unit,
    onUnassignUser: (String) -> Unit,
    onAddAttachment: () -> Unit,
    onAddComment: (String) -> Unit
) {
    var selectedTabIndex by remember { mutableStateOf(0) }
    var title by remember { mutableStateOf(card.title) }
    var description by remember { mutableStateOf(card.description ?: "") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Background gradients
        GradientBackground()

        // Bottom gradient
        BottomGradientBackground(
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        // Editable title
                        BasicTextField(
                            value = title,
                            onValueChange = {
                                title = it
                                onTitleChange(it)
                            },
                            textStyle = TextStyle(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            ),
                            singleLine = true,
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
                        onClick = { selectedTabIndex = 1 },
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
                        onClick = { selectedTabIndex = 2 },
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
                        onClick = { selectedTabIndex = 3 },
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
                        onToggleLabel = onToggleLabel,
                        onAssignUser = onAssignUser,
                        onUnassignUser = onUnassignUser
                    )
                    1 -> AttachmentsTabContent(
                        attachmentCount = card.attachmentCount ?: 0,
                        onAddAttachment = onAddAttachment
                    )
                    2 -> CommentsTabContent(
                        onAddComment = onAddComment
                    )
                    3 -> ActivityTabContent(
                        activities = emptyList(), // TODO: Implement card activity loading
                        isLoading = false
                    )
                }
            }
        }
    }
}

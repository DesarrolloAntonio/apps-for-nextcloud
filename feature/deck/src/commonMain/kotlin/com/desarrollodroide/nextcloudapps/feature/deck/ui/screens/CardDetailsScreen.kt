package com.desarrollodroide.nextcloudapps.feature.deck.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.*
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
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Label

@Composable
fun CardDetailsScreen(
    cardId: Int,
    viewModel: BoardContentViewModel,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val card = viewModel.getCardById(cardId)
    val availableLabels = uiState.board?.labels ?: emptyList()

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
        onAddAssignee = { /* TODO */ },
        onRemoveAssignee = { /* TODO */ },
        onAddAttachment = { /* TODO */ },
        onAddComment = { /* TODO */ }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CardDetailsContent(
    card: Card,
    availableLabels: List<Label>,
    onBackClick: () -> Unit,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onMarkAsDone: () -> Unit,
    onToggleLabel: (Label) -> Unit,
    onAddAssignee: (AssignedUser) -> Unit,
    onRemoveAssignee: (AssignedUser) -> Unit,
    onAddAttachment: () -> Unit,
    onAddComment: (String) -> Unit
) {
    var selectedTabIndex by remember { mutableStateOf(0) }
    val tabs = listOf("Details", "Attachments", "Comments", "Activity")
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
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        IconButton(onClick = onBackClick) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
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
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                    )
                ) {
                    Text(
                        text = "Modified: ${DateUtils.formatTimestamp(card.lastModified)} • Created: ${DateUtils.formatTimestamp(card.createdAt)}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                // Tab Row with icons
                TabRow(
                    selectedTabIndex = selectedTabIndex,
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ) {
                    tabs.forEachIndexed { index, tabTitle ->
                        Tab(
                            selected = selectedTabIndex == index,
                            onClick = { selectedTabIndex = index },
                            text = {
                                Text(
                                    text = tabTitle,
                                    fontSize = 12.sp
                                )
                            },
                            icon = {
                                when (index) {
                                    0 -> Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(20.dp))
                                    1 -> Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(20.dp))
                                    2 -> Icon(Icons.AutoMirrored.Filled.Comment, contentDescription = null, modifier = Modifier.size(20.dp))
                                    3 -> Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(20.dp))
                                }
                            }
                        )
                    }
                }

                // Tab Content
                when (selectedTabIndex) {
                    0 -> DetailsTabContent(
                        card = card,
                        availableLabels = availableLabels,
                        description = description,
                        onDescriptionChange = {
                            description = it
                            onDescriptionChange(it)
                        },
                        onMarkAsDone = onMarkAsDone,
                        onToggleLabel = onToggleLabel,
                        onAddAssignee = onAddAssignee,
                        onRemoveAssignee = onRemoveAssignee
                    )
                    1 -> AttachmentsTabContent(
                        attachmentCount = card.attachmentCount ?: 0,
                        onAddAttachment = onAddAttachment
                    )
                    2 -> CommentsTabContent(
                        onAddComment = onAddComment
                    )
                    3 -> ActivityTabContent()
                }
            }
        }
    }
}

//package com.desarrollodroide.nextcloudapps.deck.ui
//
//import androidx.compose.foundation.background
//import androidx.compose.foundation.border
//import androidx.compose.foundation.clickable
//import androidx.compose.foundation.layout.*
//import androidx.compose.foundation.lazy.LazyColumn
//import androidx.compose.foundation.lazy.LazyRow
//import androidx.compose.foundation.lazy.items
//import androidx.compose.foundation.rememberScrollState
//import androidx.compose.foundation.shape.CircleShape
//import androidx.compose.foundation.shape.RoundedCornerShape
//import androidx.compose.foundation.text.BasicTextField
//import androidx.compose.foundation.verticalScroll
//import androidx.compose.material.icons.Icons
//import androidx.compose.material.icons.filled.*
//import androidx.compose.material3.*
//import androidx.compose.runtime.*
//import androidx.compose.ui.Alignment
//import androidx.compose.ui.Modifier
//import androidx.compose.ui.draw.clip
//import androidx.compose.ui.graphics.Color
//import androidx.compose.ui.text.font.FontWeight
//import androidx.compose.ui.text.input.TextFieldValue
//import androidx.compose.ui.unit.dp
//import androidx.compose.ui.unit.sp
//import com.desarrollodroide.nextcloudapps.deck.ui.utils.parseHexColor
//import com.desarrollodroide.nextcloudapps.deck.viewmodel.DeckCardDetailViewModel
//import com.desarrollodroide.nextcloudapps.model.deck.*
//import org.koin.compose.viewmodel.koinViewModel
//import org.koin.core.parameter.parametersOf
//
//@OptIn(ExperimentalMaterial3Api::class)
//@Composable
//fun DeckCardDetailScreen(
//    boardId: Long,
//    stackId: Long,
//    cardId: Long,
//    onBackClick: () -> Unit,
//    viewModel: DeckCardDetailViewModel = koinViewModel {
//        parametersOf(boardId, stackId, cardId)
//    }
//) {
//    val uiState by viewModel.uiState.collectAsState()
//    var isEditingTitle by remember { mutableStateOf(false) }
//    var isEditingDescription by remember { mutableStateOf(false) }
//    var showLabelDialog by remember { mutableStateOf(false) }
//    var showAssignUserDialog by remember { mutableStateOf(false) }
//    var showDueDateDialog by remember { mutableStateOf(false) }
//
//    Scaffold(
//        topBar = {
//            TopAppBar(
//                title = { Text("Card Details") },
//                navigationIcon = {
//                    IconButton(onClick = onBackClick) {
//                        Icon(Icons.Default.Close, contentDescription = "Close")
//                    }
//                },
//                actions = {
//                    if (uiState.card?.done == null) {
//                        IconButton(onClick = viewModel::markAsDone) {
//                            Icon(Icons.Default.CheckCircle, contentDescription = "Mark as Done")
//                        }
//                    }
//
//                    IconButton(onClick = viewModel::archiveCard) {
//                        Icon(Icons.Default.Archive, contentDescription = "Archive")
//                    }
//
//                    IconButton(onClick = viewModel::deleteCard) {
//                        Icon(Icons.Default.Delete, contentDescription = "Delete")
//                    }
//                }
//            )
//        }
//    ) { paddingValues ->
//        Box(
//            modifier = Modifier
//                .fillMaxSize()
//                .padding(paddingValues)
//        ) {
//            when {
//                uiState.isLoading -> {
//                    CircularProgressIndicator(
//                        modifier = Modifier.align(Alignment.Center)
//                    )
//                }
//
//                uiState.error != null -> {
//                    ErrorMessage(
//                        message = uiState.error,
//                        onRetry = viewModel::refresh,
//                        modifier = Modifier.align(Alignment.Center)
//                    )
//                }
//
//                uiState.card != null -> {
//                    CardDetailContent(
//                        card = uiState.card,
//                        comments = uiState.comments,
//                        board = uiState.board,
//                        isEditingTitle = isEditingTitle,
//                        isEditingDescription = isEditingDescription,
//                        onTitleClick = { isEditingTitle = true },
//                        onTitleSave = { newTitle ->
//                            viewModel.updateTitle(newTitle)
//                            isEditingTitle = false
//                        },
//                        onDescriptionClick = { isEditingDescription = true },
//                        onDescriptionSave = { newDescription ->
//                            viewModel.updateDescription(newDescription)
//                            isEditingDescription = false
//                        },
//                        onAddLabel = { showLabelDialog = true },
//                        onRemoveLabel = viewModel::removeLabel,
//                        onAddUser = { showAssignUserDialog = true },
//                        onRemoveUser = viewModel::removeUser,
//                        onSetDueDate = { showDueDateDialog = true },
//                        onAddComment = viewModel::addComment,
//                        onDeleteComment = viewModel::deleteComment,
//                        onAddAttachment = { /* TODO */ }
//                    )
//                }
//            }
//        }
//    }
//
//    // Dialogs
//    if (showLabelDialog) {
//        LabelSelectionDialog(
//            availableLabels = uiState.board?.labels ?: emptyList(),
//            selectedLabels = uiState.card?.labels ?: emptyList(),
//            onDismiss = { showLabelDialog = false },
//            onSelectLabel = { label ->
//                viewModel.addLabel(label)
//                showLabelDialog = false
//            }
//        )
//    }
//
//    if (showAssignUserDialog) {
//        UserSelectionDialog(
//            availableUsers = uiState.board?.users ?: emptyList(),
//            assignedUsers = uiState.card?.assignedUsers?.map { it.participant } ?: emptyList(),
//            onDismiss = { showAssignUserDialog = false },
//            onSelectUser = { user ->
//                viewModel.assignUser(user)
//                showAssignUserDialog = false
//            }
//        )
//    }
//}
//
//@Composable
//private fun CardDetailContent(
//    card: Card,
//    comments: List<Comment>,
//    board: Board?,
//    isEditingTitle: Boolean,
//    isEditingDescription: Boolean,
//    onTitleClick: () -> Unit,
//    onTitleSave: (String) -> Unit,
//    onDescriptionClick: () -> Unit,
//    onDescriptionSave: (String) -> Unit,
//    onAddLabel: () -> Unit,
//    onRemoveLabel: (Label) -> Unit,
//    onAddUser: () -> Unit,
//    onRemoveUser: (AssignedUser) -> Unit,
//    onSetDueDate: () -> Unit,
//    onAddComment: (String) -> Unit,
//    onDeleteComment: (Comment) -> Unit,
//    onAddAttachment: () -> Unit
//) {
//    Column(
//        modifier = Modifier
//            .fillMaxSize()
//            .verticalScroll(rememberScrollState())
//            .padding(16.dp)
//    ) {
//        // Title
//        if (isEditingTitle) {
//            var titleText by remember { mutableStateOf(card.title) }
//            OutlinedTextField(
//                value = titleText,
//                onValueChange = { titleText = it },
//                modifier = Modifier.fillMaxWidth(),
//                label = { Text("Title") },
//                trailingIcon = {
//                    Row {
//                        IconButton(onClick = { onTitleSave(titleText) }) {
//                            Icon(Icons.Default.Check, contentDescription = "Save")
//                        }
//                        IconButton(onClick = { onTitleClick() }) {
//                            Icon(Icons.Default.Close, contentDescription = "Cancel")
//                        }
//                    }
//                }
//            )
//        } else {
//            Text(
//                text = card.title,
//                style = MaterialTheme.typography.headlineMedium,
//                fontWeight = FontWeight.Bold,
//                modifier = Modifier
//                    .fillMaxWidth()
//                    .clickable { onTitleClick() }
//                    .padding(vertical = 8.dp)
//            )
//        }
//
//        // Labels Section
//        Card(
//            modifier = Modifier
//                .fillMaxWidth()
//                .padding(vertical = 8.dp)
//        ) {
//            Column(modifier = Modifier.padding(16.dp)) {
//                Row(
//                    modifier = Modifier.fillMaxWidth(),
//                    horizontalArrangement = Arrangement.SpaceBetween,
//                    verticalAlignment = Alignment.CenterVertically
//                ) {
//                    Row(verticalAlignment = Alignment.CenterVertically) {
//                        Icon(Icons.Default.Label, contentDescription = null)
//                        Spacer(modifier = Modifier.width(8.dp))
//                        Text("Labels", fontWeight = FontWeight.Medium)
//                    }
//                    IconButton(onClick = onAddLabel) {
//                        Icon(Icons.Default.Add, contentDescription = "Add Label")
//                    }
//                }
//
//                if (!card.labels.isNullOrEmpty()) {
//                    LazyRow(
//                        horizontalArrangement = Arrangement.spacedBy(8.dp),
//                        modifier = Modifier.padding(top = 8.dp)
//                    ) {
//                        items(card.labels) { label ->
//                            RemovableLabelChip(
//                                label = label,
//                                onRemove = { onRemoveLabel(label) }
//                            )
//                        }
//                    }
//                } else {
//                    Text(
//                        text = "No labels",
//                        style = MaterialTheme.typography.bodySmall,
//                        color = MaterialTheme.colorScheme.onSurfaceVariant,
//                        modifier = Modifier.padding(top = 8.dp)
//                    )
//                }
//            }
//        }
//
//        // Assigned Users Section
//        Card(
//            modifier = Modifier
//                .fillMaxWidth()
//                .padding(vertical = 8.dp)
//        ) {
//            Column(modifier = Modifier.padding(16.dp)) {
//                Row(
//                    modifier = Modifier.fillMaxWidth(),
//                    horizontalArrangement = Arrangement.SpaceBetween,
//                    verticalAlignment = Alignment.CenterVertically
//                ) {
//                    Row(verticalAlignment = Alignment.CenterVertically) {
//                        Icon(Icons.Default.Person, contentDescription = null)
//                        Spacer(modifier = Modifier.width(8.dp))
//                        Text("Assigned Users", fontWeight = FontWeight.Medium)
//                    }
//                    IconButton(onClick = onAddUser) {
//                        Icon(Icons.Default.Add, contentDescription = "Add User")
//                    }
//                }
//
//                if (!card.assignedUsers.isNullOrEmpty()) {
//                    Column(
//                        verticalArrangement = Arrangement.spacedBy(8.dp),
//                        modifier = Modifier.padding(top = 8.dp)
//                    ) {
//                        card.assignedUsers.forEach { assignedUser ->
//                            RemovableUserChip(
//                                user = assignedUser.participant,
//                                onRemove = { onRemoveUser(assignedUser) }
//                            )
//                        }
//                    }
//                } else {
//                    Text(
//                        text = "No assigned users",
//                        style = MaterialTheme.typography.bodySmall,
//                        color = MaterialTheme.colorScheme.onSurfaceVariant,
//                        modifier = Modifier.padding(top = 8.dp)
//                    )
//                }
//            }
//        }
//
//        // Due Date Section
//        Card(
//            modifier = Modifier
//                .fillMaxWidth()
//                .padding(vertical = 8.dp)
//                .clickable { onSetDueDate() }
//        ) {
//            Row(
//                modifier = Modifier
//                    .fillMaxWidth()
//                    .padding(16.dp),
//                horizontalArrangement = Arrangement.SpaceBetween,
//                verticalAlignment = Alignment.CenterVertically
//            ) {
//                Row(verticalAlignment = Alignment.CenterVertically) {
//                    Icon(Icons.Default.Schedule, contentDescription = null)
//                    Spacer(modifier = Modifier.width(8.dp))
//                    Text("Due Date", fontWeight = FontWeight.Medium)
//                }
//
//                Text(
//                    text = card.duedate ?: "Not set",
//                    style = MaterialTheme.typography.bodyMedium,
//                    color = if (card.overdue > 0) MaterialTheme.colorScheme.error
//                           else MaterialTheme.colorScheme.onSurface
//                )
//            }
//        }
//
//        // Description Section
//        Card(
//            modifier = Modifier
//                .fillMaxWidth()
//                .padding(vertical = 8.dp)
//        ) {
//            Column(modifier = Modifier.padding(16.dp)) {
//                Row(
//                    modifier = Modifier.fillMaxWidth(),
//                    verticalAlignment = Alignment.CenterVertically
//                ) {
//                    Icon(Icons.Default.Description, contentDescription = null)
//                    Spacer(modifier = Modifier.width(8.dp))
//                    Text("Description", fontWeight = FontWeight.Medium)
//                }
//
//                if (isEditingDescription) {
//                    var descriptionText by remember {
//                        mutableStateOf(card.description ?: "")
//                    }
//                    OutlinedTextField(
//                        value = descriptionText,
//                        onValueChange = { descriptionText = it },
//                        modifier = Modifier
//                            .fillMaxWidth()
//                            .padding(top = 8.dp),
//                        minLines = 3,
//                        placeholder = { Text("Add a description...") }
//                    )
//                    Row(
//                        modifier = Modifier.padding(top = 8.dp),
//                        horizontalArrangement = Arrangement.End
//                    ) {
//                        TextButton(onClick = { onDescriptionClick() }) {
//                            Text("Cancel")
//                        }
//                        TextButton(onClick = { onDescriptionSave(descriptionText) }) {
//                            Text("Save")
//                        }
//                    }
//                } else {
//                    Text(
//                        text = card.description ?: "No description",
//                        style = MaterialTheme.typography.bodyMedium,
//                        color = if (card.description == null)
//                            MaterialTheme.colorScheme.onSurfaceVariant
//                            else MaterialTheme.colorScheme.onSurface,
//                        modifier = Modifier
//                            .fillMaxWidth()
//                            .clickable { onDescriptionClick() }
//                            .padding(top = 8.dp)
//                    )
//                }
//            }
//        }
//
//        // Attachments Section
//        Card(
//            modifier = Modifier
//                .fillMaxWidth()
//                .padding(vertical = 8.dp)
//        ) {
//            Column(modifier = Modifier.padding(16.dp)) {
//                Row(
//                    modifier = Modifier.fillMaxWidth(),
//                    horizontalArrangement = Arrangement.SpaceBetween,
//                    verticalAlignment = Alignment.CenterVertically
//                ) {
//                    Row(verticalAlignment = Alignment.CenterVertically) {
//                        Icon(Icons.Default.AttachFile, contentDescription = null)
//                        Spacer(modifier = Modifier.width(8.dp))
//                        Text("Attachments", fontWeight = FontWeight.Medium)
//                        card.attachmentCount?.let { count ->
//                            if (count > 0) {
//                                Text(
//                                    text = " ($count)",
//                                    style = MaterialTheme.typography.bodySmall,
//                                    color = MaterialTheme.colorScheme.onSurfaceVariant
//                                )
//                            }
//                        }
//                    }
//                    IconButton(onClick = onAddAttachment) {
//                        Icon(Icons.Default.Add, contentDescription = "Add Attachment")
//                    }
//                }
//
//                if (card.attachments?.isNotEmpty() == true) {
//                    Column(
//                        verticalArrangement = Arrangement.spacedBy(8.dp),
//                        modifier = Modifier.padding(top = 8.dp)
//                    ) {
//                        card.attachments.forEach { attachment ->
//                            AttachmentItem(attachment = attachment)
//                        }
//                    }
//                } else {
//                    Text(
//                        text = "No attachments",
//                        style = MaterialTheme.typography.bodySmall,
//                        color = MaterialTheme.colorScheme.onSurfaceVariant,
//                        modifier = Modifier.padding(top = 8.dp)
//                    )
//                }
//            }
//        }
//
//        // Comments Section
//        CommentsSection(
//            comments = comments,
//            onAddComment = onAddComment,
//            onDeleteComment = onDeleteComment
//        )
//    }
//}
//
//@Composable
//private fun RemovableLabelChip(
//    label: Label,
//    onRemove: () -> Unit
//) {
//    Surface(
//        shape = RoundedCornerShape(16.dp),
//        color = parseHexColor(label.color)
//    ) {
//        Row(
//            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
//            verticalAlignment = Alignment.CenterVertically
//        ) {
//            Text(
//                text = label.title,
//                style = MaterialTheme.typography.bodySmall,
//                color = Color.White
//            )
//            Spacer(modifier = Modifier.width(4.dp))
//            Icon(
//                Icons.Default.Close,
//                contentDescription = "Remove",
//                modifier = Modifier
//                    .size(16.dp)
//                    .clickable { onRemove() },
//                tint = Color.White
//            )
//        }
//    }
//}
//
//@Composable
//private fun RemovableUserChip(
//    user: Owner,
//    onRemove: () -> Unit
//) {
//    Surface(
//        shape = RoundedCornerShape(16.dp),
//        color = MaterialTheme.colorScheme.secondaryContainer
//    ) {
//        Row(
//            modifier = Modifier.padding(8.dp),
//            verticalAlignment = Alignment.CenterVertically
//        ) {
//            UserAvatar(
//                displayName = user.displayname ?: user.uid,
//                size = 24.dp
//            )
//            Spacer(modifier = Modifier.width(8.dp))
//            Text(
//                text = user.displayname ?: user.uid,
//                style = MaterialTheme.typography.bodySmall
//            )
//            Spacer(modifier = Modifier.width(4.dp))
//            Icon(
//                Icons.Default.Close,
//                contentDescription = "Remove",
//                modifier = Modifier
//                    .size(16.dp)
//                    .clickable { onRemove() }
//            )
//        }
//    }
//}
//
//@Composable
//private fun AttachmentItem(attachment: Attachment) {
//    Row(
//        modifier = Modifier
//            .fillMaxWidth()
//            .padding(vertical = 4.dp),
//        verticalAlignment = Alignment.CenterVertically
//    ) {
//        Icon(
//            Icons.Default.InsertDriveFile,
//            contentDescription = null,
//            modifier = Modifier.size(24.dp)
//        )
//        Spacer(modifier = Modifier.width(8.dp))
//        Text(
//            text = attachment.basename ?: "Unnamed file",
//            style = MaterialTheme.typography.bodyMedium,
//            modifier = Modifier.weight(1f)
//        )
//    }
//}
//
//@Composable
//private fun CommentsSection(
//    comments: List<Comment>,
//    onAddComment: (String) -> Unit,
//    onDeleteComment: (Comment) -> Unit
//) {
//    var newComment by remember { mutableStateOf("") }
//
//    Card(
//        modifier = Modifier
//            .fillMaxWidth()
//            .padding(vertical = 8.dp)
//    ) {
//        Column(modifier = Modifier.padding(16.dp)) {
//            Row(
//                modifier = Modifier.fillMaxWidth(),
//                verticalAlignment = Alignment.CenterVertically
//            ) {
//                Icon(Icons.Default.Comment, contentDescription = null)
//                Spacer(modifier = Modifier.width(8.dp))
//                Text("Comments", fontWeight = FontWeight.Medium)
//                Text(
//                    text = " (${comments.size})",
//                    style = MaterialTheme.typography.bodySmall,
//                    color = MaterialTheme.colorScheme.onSurfaceVariant
//                )
//            }
//
//            // Add comment input
//            OutlinedTextField(
//                value = newComment,
//                onValueChange = { newComment = it },
//                modifier = Modifier
//                    .fillMaxWidth()
//                    .padding(top = 12.dp),
//                placeholder = { Text("Add a comment...") },
//                trailingIcon = {
//                    if (newComment.isNotBlank()) {
//                        IconButton(onClick = {
//                            onAddComment(newComment)
//                            newComment = ""
//                        }) {
//                            Icon(Icons.Default.Send, contentDescription = "Send")
//                        }
//                    }
//                }
//            )
//
//            // Comments list
//            if (comments.isNotEmpty()) {
//                Spacer(modifier = Modifier.height(16.dp))
//                comments.forEach { comment ->
//                    CommentItem(
//                        comment = comment,
//                        onDelete = { onDeleteComment(comment) }
//                    )
//                    Divider(modifier = Modifier.padding(vertical = 8.dp))
//                }
//            }
//        }
//    }
//}
//
//@Composable
//private fun CommentItem(
//    comment: Comment,
//    onDelete: () -> Unit
//) {
//    Row(
//        modifier = Modifier.fillMaxWidth(),
//        horizontalArrangement = Arrangement.SpaceBetween
//    ) {
//        Row(modifier = Modifier.weight(1f)) {
//            UserAvatar(
//                displayName = comment.actorDisplayName,
//                size = 32.dp
//            )
//            Spacer(modifier = Modifier.width(8.dp))
//            Column {
//                Text(
//                    text = comment.actorDisplayName,
//                    style = MaterialTheme.typography.labelMedium,
//                    fontWeight = FontWeight.Bold
//                )
//                Text(
//                    text = comment.message,
//                    style = MaterialTheme.typography.bodyMedium
//                )
//                Text(
//                    text = formatTimestamp(comment.creationDateTime),
//                    style = MaterialTheme.typography.labelSmall,
//                    color = MaterialTheme.colorScheme.onSurfaceVariant
//                )
//            }
//        }
//
//        IconButton(onClick = onDelete) {
//            Icon(
//                Icons.Default.Delete,
//                contentDescription = "Delete",
//                modifier = Modifier.size(18.dp)
//            )
//        }
//    }
//}
//
//@Composable
//private fun UserAvatar(
//    displayName: String,
//    size: androidx.compose.ui.unit.Dp
//) {
//    Box(
//        modifier = Modifier
//            .size(size)
//            .clip(CircleShape)
//            .background(MaterialTheme.colorScheme.primary),
//        contentAlignment = Alignment.Center
//    ) {
//        Text(
//            text = displayName.take(1).uppercase(),
//            style = MaterialTheme.typography.labelSmall,
//            color = MaterialTheme.colorScheme.onPrimary,
//            fontSize = (size.value * 0.5).sp
//        )
//    }
//}
//
//@Composable
//private fun LabelSelectionDialog(
//    availableLabels: List<Label>,
//    selectedLabels: List<Label>,
//    onDismiss: () -> Unit,
//    onSelectLabel: (Label) -> Unit
//) {
//    AlertDialog(
//        onDismissRequest = onDismiss,
//        title = { Text("Select Label") },
//        text = {
//            LazyColumn {
//                items(availableLabels.filter { label ->
//                    selectedLabels.none { it.id == label.id }
//                }) { label ->
//                    Row(
//                        modifier = Modifier
//                            .fillMaxWidth()
//                            .clickable { onSelectLabel(label) }
//                            .padding(vertical = 8.dp),
//                        verticalAlignment = Alignment.CenterVertically
//                    ) {
//                        Box(
//                            modifier = Modifier
//                                .size(24.dp)
//                                .background(
//                                    parseHexColor(label.color),
//                                    RoundedCornerShape(4.dp)
//                                )
//                        )
//                        Spacer(modifier = Modifier.width(12.dp))
//                        Text(label.title)
//                    }
//                }
//            }
//        },
//        confirmButton = {
//            TextButton(onClick = onDismiss) {
//                Text("Close")
//            }
//        }
//    )
//}
//
//@Composable
//private fun UserSelectionDialog(
//    availableUsers: List<Owner>,
//    assignedUsers: List<Owner>,
//    onDismiss: () -> Unit,
//    onSelectUser: (Owner) -> Unit
//) {
//    AlertDialog(
//        onDismissRequest = onDismiss,
//        title = { Text("Assign User") },
//        text = {
//            LazyColumn {
//                items(availableUsers.filter { user ->
//                    assignedUsers.none { it.uid == user.uid }
//                }) { user ->
//                    Row(
//                        modifier = Modifier
//                            .fillMaxWidth()
//                            .clickable { onSelectUser(user) }
//                            .padding(vertical = 8.dp),
//                        verticalAlignment = Alignment.CenterVertically
//                    ) {
//                        UserAvatar(
//                            displayName = user.displayname ?: user.uid,
//                            size = 32.dp
//                        )
//                        Spacer(modifier = Modifier.width(12.dp))
//                        Text(user.displayname ?: user.uid)
//                    }
//                }
//            }
//        },
//        confirmButton = {
//            TextButton(onClick = onDismiss) {
//                Text("Close")
//            }
//        }
//    )
//}
//
//@Composable
//private fun ErrorMessage(
//    message: String,
//    onRetry: () -> Unit,
//    modifier: Modifier = Modifier
//) {
//    Column(
//        modifier = modifier,
//        horizontalAlignment = Alignment.CenterHorizontally
//    ) {
//        Icon(
//            Icons.Default.Error,
//            contentDescription = null,
//            modifier = Modifier.size(48.dp),
//            tint = MaterialTheme.colorScheme.error
//        )
//        Spacer(modifier = Modifier.height(16.dp))
//        Text(
//            text = message,
//            style = MaterialTheme.typography.bodyLarge,
//            color = MaterialTheme.colorScheme.error
//        )
//        Spacer(modifier = Modifier.height(16.dp))
//        Button(onClick = onRetry) {
//            Text("Retry")
//        }
//    }
//}
//
//private fun formatTimestamp(timestamp: String): String {
//    // TODO: Implement proper timestamp formatting
//    return timestamp
//}

//package com.desarrollodroide.nextcloudapps.deck.ui
//
//import androidx.compose.foundation.background
//import androidx.compose.foundation.border
//import androidx.compose.foundation.clickable
//import androidx.compose.foundation.horizontalScroll
//import androidx.compose.foundation.layout.*
//import androidx.compose.foundation.lazy.LazyColumn
//import androidx.compose.foundation.lazy.items
//import androidx.compose.foundation.rememberScrollState
//import androidx.compose.foundation.shape.CircleShape
//import androidx.compose.foundation.shape.RoundedCornerShape
//import androidx.compose.material.icons.Icons
//import androidx.compose.material.icons.filled.*
//import androidx.compose.material3.*
//import androidx.compose.runtime.*
//import androidx.compose.ui.Alignment
//import androidx.compose.ui.Modifier
//import androidx.compose.ui.draw.clip
//import androidx.compose.ui.graphics.Color
//import androidx.compose.ui.text.font.FontWeight
//import androidx.compose.ui.text.style.TextOverflow
//import androidx.compose.ui.unit.dp
//import androidx.compose.ui.unit.sp
//import com.desarrollodroide.nextcloudapps.deck.ui.utils.parseHexColor
//import com.desarrollodroide.nextcloudapps.deck.viewmodel.DeckBoardDetailViewModel
//import com.desarrollodroide.nextcloudapps.model.deck.Card
//import com.desarrollodroide.nextcloudapps.model.deck.Label
//import com.desarrollodroide.nextcloudapps.model.deck.Stack
//import org.koin.compose.viewmodel.koinViewModel
//import org.koin.core.parameter.parametersOf
//
//@OptIn(ExperimentalMaterial3Api::class)
//@Composable
//fun DeckBoardDetailScreen(
//    boardId: Long,
//    onBackClick: () -> Unit,
//    onCardClick: (Card) -> Unit,
//    viewModel: DeckBoardDetailViewModel = koinViewModel { parametersOf(boardId) }
//) {
//    val uiState by viewModel.uiState.collectAsState()
//    var showCreateStackDialog by remember { mutableStateOf(false) }
//    var showFilterDialog by remember { mutableStateOf(false) }
//
//    Scaffold(
//        topBar = {
//            TopAppBar(
//                title = {
//                    Text(
//                        text = uiState.board?.title ?: "Board",
//                        maxLines = 1,
//                        overflow = TextOverflow.Ellipsis
//                    )
//                },
//                navigationIcon = {
//                    IconButton(onClick = onBackClick) {
//                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
//                    }
//                },
//                actions = {
//                    IconButton(onClick = { showFilterDialog = true }) {
//                        Icon(Icons.Default.FilterList, contentDescription = "Filter")
//                    }
//                    IconButton(onClick = viewModel::refresh) {
//                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
//                    }
//                    IconButton(onClick = { showCreateStackDialog = true }) {
//                        Icon(Icons.Default.Add, contentDescription = "Add Stack")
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
//                        message = uiState.error?:"Unknown error",
//                        onRetry = viewModel::refresh,
//                        modifier = Modifier.align(Alignment.Center)
//                    )
//                }
//
//                else -> {
//                    BoardContent(
//                        stacks = uiState.stacks,
//                        onCardClick = onCardClick,
//                        onAddCard = viewModel::createCard,
//                        onMoveCard = viewModel::moveCard,
//                        onArchiveCard = viewModel::archiveCard,
//                        onDeleteStack = viewModel::deleteStack,
//                        onEditStack = viewModel::updateStack
//                    )
//                }
//            }
//        }
//    }
//
//    if (showCreateStackDialog) {
//        CreateStackDialog(
//            onDismiss = { showCreateStackDialog = false },
//            onCreate = { title ->
//                viewModel.createStack(title)
//                showCreateStackDialog = false
//            }
//        )
//    }
//
//    if (showFilterDialog) {
//        FilterDialog(
//            selectedLabels = uiState.selectedLabels,
//            selectedUsers = uiState.selectedUsers,
//            allLabels = uiState.board?.labels ?: emptyList(),
//            allUsers = uiState.board?.users ?: emptyList(),
//            onDismiss = { showFilterDialog = false },
//            onApplyFilter = { labels, users ->
//                viewModel.applyFilter(labels, users)
//                showFilterDialog = false
//            }
//        )
//    }
//}
//
//@Composable
//private fun BoardContent(
//    stacks: List<Stack>,
//    onCardClick: (Card) -> Unit,
//    onAddCard: (Long, String) -> Unit,
//    onMoveCard: (Card, Long) -> Unit,
//    onArchiveCard: (Card) -> Unit,
//    onDeleteStack: (Long) -> Unit,
//    onEditStack: (Long, String) -> Unit
//) {
//    Row(
//        modifier = Modifier
//            .fillMaxSize()
//            .horizontalScroll(rememberScrollState())
//            .padding(horizontal = 8.dp),
//        horizontalArrangement = Arrangement.spacedBy(8.dp)
//    ) {
//        stacks.forEach { stack ->
//            StackColumn(
//                stack = stack,
//                onCardClick = onCardClick,
//                onAddCard = { title -> onAddCard(stack.id, title) },
//                onMoveCard = onMoveCard,
//                onArchiveCard = onArchiveCard,
//                onDeleteStack = { onDeleteStack(stack.id) },
//                onEditTitle = { newTitle -> onEditStack(stack.id, newTitle) }
//            )
//        }
//    }
//}
//
//@OptIn(ExperimentalMaterial3Api::class)
//@Composable
//private fun StackColumn(
//    stack: Stack,
//    onCardClick: (Card) -> Unit,
//    onAddCard: (String) -> Unit,
//    onMoveCard: (Card, Long) -> Unit,
//    onArchiveCard: (Card) -> Unit,
//    onDeleteStack: () -> Unit,
//    onEditTitle: (String) -> Unit
//) {
//    var isAddingCard by remember { mutableStateOf(false) }
//    var showStackMenu by remember { mutableStateOf(false) }
//
//    Card(
//        modifier = Modifier
//            .width(300.dp)
//            .fillMaxHeight()
//            .padding(vertical = 8.dp),
//        colors = CardDefaults.cardColors(
//            containerColor = MaterialTheme.colorScheme.surface
//        )
//    ) {
//        Column(
//            modifier = Modifier
//                .fillMaxSize()
//                .padding(8.dp)
//        ) {
//            // Stack Header
//            Row(
//                modifier = Modifier
//                    .fillMaxWidth()
//                    .padding(horizontal = 8.dp, vertical = 4.dp),
//                horizontalArrangement = Arrangement.SpaceBetween,
//                verticalAlignment = Alignment.CenterVertically
//            ) {
//                Text(
//                    text = stack.title,
//                    style = MaterialTheme.typography.titleMedium,
//                    fontWeight = FontWeight.Bold,
//                    modifier = Modifier.weight(1f)
//                )
//
//                Box {
//                    IconButton(onClick = { showStackMenu = true }) {
//                        Icon(Icons.Default.MoreVert, contentDescription = "Stack Menu")
//                    }
//
//                    DropdownMenu(
//                        expanded = showStackMenu,
//                        onDismissRequest = { showStackMenu = false }
//                    ) {
//                        DropdownMenuItem(
//                            text = { Text("Edit Title") },
//                            onClick = {
//                                showStackMenu = false
//                                // TODO: Show edit dialog
//                            }
//                        )
//                        DropdownMenuItem(
//                            text = { Text("Delete Stack") },
//                            onClick = {
//                                showStackMenu = false
//                                onDeleteStack()
//                            }
//                        )
//                    }
//                }
//            }
//
//            Divider(modifier = Modifier.padding(vertical = 4.dp))
//
//            // Cards List
//            LazyColumn(
//                modifier = Modifier
//                    .weight(1f)
//                    .fillMaxWidth(),
//                verticalArrangement = Arrangement.spacedBy(8.dp)
//            ) {
//                items(stack.cards) { card ->
//                    CardItem(
//                        card = card,
//                        onClick = { onCardClick(card) },
//                        onArchive = { onArchiveCard(card) }
//                    )
//                }
//
//                // Add Card Button/Input
//                item {
//                    if (isAddingCard) {
//                        AddCardInput(
//                            onAdd = { title ->
//                                onAddCard(title)
//                                isAddingCard = false
//                            },
//                            onCancel = { isAddingCard = false }
//                        )
//                    } else {
//                        TextButton(
//                            onClick = { isAddingCard = true },
//                            modifier = Modifier.fillMaxWidth()
//                        ) {
//                            Icon(Icons.Default.Add, contentDescription = null)
//                            Spacer(modifier = Modifier.width(4.dp))
//                            Text("Add Card")
//                        }
//                    }
//                }
//            }
//        }
//    }
//}
//
//@Composable
//private fun CardItem(
//    card: Card,
//    onClick: () -> Unit,
//    onArchive: () -> Unit
//) {
//    var showMenu by remember { mutableStateOf(false) }
//
//    Card(
//        modifier = Modifier
//            .fillMaxWidth()
//            .clickable { onClick() },
//        colors = CardDefaults.cardColors(
//            containerColor = MaterialTheme.colorScheme.surfaceVariant
//        )
//    ) {
//        Column(
//            modifier = Modifier
//                .fillMaxWidth()
//                .padding(12.dp)
//        ) {
//            // Labels
//            if (!card.labels.isNullOrEmpty()) {
//                Row(
//                    modifier = Modifier
//                        .fillMaxWidth()
//                        .padding(bottom = 8.dp),
//                    horizontalArrangement = Arrangement.spacedBy(4.dp)
//                ) {
//                    card.labels.forEach { label ->
//                        LabelChip(label = label)
//                    }
//                }
//            }
//
//            // Title
//            Text(
//                text = card.title,
//                style = MaterialTheme.typography.bodyLarge,
//                fontWeight = FontWeight.Medium
//            )
//
//            // Description preview
//            card.description?.let { desc ->
//                if (desc.isNotBlank()) {
//                    Text(
//                        text = desc,
//                        style = MaterialTheme.typography.bodySmall,
//                        color = MaterialTheme.colorScheme.onSurfaceVariant,
//                        maxLines = 2,
//                        overflow = TextOverflow.Ellipsis,
//                        modifier = Modifier.padding(top = 4.dp)
//                    )
//                }
//            }
//
//            // Card Footer
//            Row(
//                modifier = Modifier
//                    .fillMaxWidth()
//                    .padding(top = 8.dp),
//                horizontalArrangement = Arrangement.SpaceBetween,
//                verticalAlignment = Alignment.CenterVertically
//            ) {
//                Row(
//                    horizontalArrangement = Arrangement.spacedBy(8.dp),
//                    verticalAlignment = Alignment.CenterVertically
//                ) {
//                    // Due date
//                    card.duedate?.let {
//                        Row(verticalAlignment = Alignment.CenterVertically) {
//                            Icon(
//                                Icons.Default.Schedule,
//                                contentDescription = null,
//                                modifier = Modifier.size(16.dp),
//                                tint = if (card.overdue > 0) MaterialTheme.colorScheme.error
//                                       else MaterialTheme.colorScheme.onSurfaceVariant
//                            )
//                            Spacer(modifier = Modifier.width(4.dp))
//                            Text(
//                                text = formatDueDate(it),
//                                style = MaterialTheme.typography.labelSmall,
//                                color = if (card.overdue > 0) MaterialTheme.colorScheme.error
//                                       else MaterialTheme.colorScheme.onSurfaceVariant
//                            )
//                        }
//                    }
//
//                    // Comments
//                    if (card.commentsUnread > 0) {
//                        Row(verticalAlignment = Alignment.CenterVertically) {
//                            Icon(
//                                Icons.Default.Comment,
//                                contentDescription = null,
//                                modifier = Modifier.size(16.dp),
//                                tint = MaterialTheme.colorScheme.primary
//                            )
//                            Spacer(modifier = Modifier.width(2.dp))
//                            Text(
//                                text = card.commentsUnread.toString(),
//                                style = MaterialTheme.typography.labelSmall,
//                                color = MaterialTheme.colorScheme.primary
//                            )
//                        }
//                    }
//
//                    // Attachments
//                    card.attachmentCount?.let { count ->
//                        if (count > 0) {
//                            Row(verticalAlignment = Alignment.CenterVertically) {
//                                Icon(
//                                    Icons.Default.AttachFile,
//                                    contentDescription = null,
//                                    modifier = Modifier.size(16.dp),
//                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
//                                )
//                                Spacer(modifier = Modifier.width(2.dp))
//                                Text(
//                                    text = count.toString(),
//                                    style = MaterialTheme.typography.labelSmall,
//                                    color = MaterialTheme.colorScheme.onSurfaceVariant
//                                )
//                            }
//                        }
//                    }
//                }
//
//                // Assigned Users
//                if (!card.assignedUsers.isNullOrEmpty()) {
//                    Row(
//                        horizontalArrangement = Arrangement.spacedBy((-8).dp)
//                    ) {
//                        card.assignedUsers.take(3).forEach { user ->
//                            UserAvatar(
//                                displayName = user.participant.displayname ?: user.participant.uid,
//                                size = 24.dp
//                            )
//                        }
//                        if (card.assignedUsers.size > 3) {
//                            Box(
//                                modifier = Modifier
//                                    .size(24.dp)
//                                    .clip(CircleShape)
//                                    .background(MaterialTheme.colorScheme.surfaceVariant)
//                                    .border(1.dp, MaterialTheme.colorScheme.surface, CircleShape),
//                                contentAlignment = Alignment.Center
//                            ) {
//                                Text(
//                                    text = "+${card.assignedUsers.size - 3}",
//                                    style = MaterialTheme.typography.labelSmall,
//                                    fontSize = 10.sp
//                                )
//                            }
//                        }
//                    }
//                }
//            }
//        }
//    }
//}
//
//@Composable
//private fun LabelChip(label: Label) {
//    Surface(
//        modifier = Modifier.height(20.dp),
//        shape = RoundedCornerShape(4.dp),
//        color = parseHexColor(label.color)
//    ) {
//        Text(
//            text = label.title,
//            style = MaterialTheme.typography.labelSmall,
//            color = Color.White,
//            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
//        )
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
//            .background(MaterialTheme.colorScheme.primary)
//            .border(1.dp, MaterialTheme.colorScheme.surface, CircleShape),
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
//private fun AddCardInput(
//    onAdd: (String) -> Unit,
//    onCancel: () -> Unit
//) {
//    var title by remember { mutableStateOf("") }
//
//    Card(
//        modifier = Modifier.fillMaxWidth(),
//        colors = CardDefaults.cardColors(
//            containerColor = MaterialTheme.colorScheme.primaryContainer
//        )
//    ) {
//        Column(
//            modifier = Modifier
//                .fillMaxWidth()
//                .padding(8.dp)
//        ) {
//            OutlinedTextField(
//                value = title,
//                onValueChange = { title = it },
//                placeholder = { Text("Card title...") },
//                modifier = Modifier.fillMaxWidth(),
//                singleLine = true
//            )
//
//            Row(
//                modifier = Modifier
//                    .fillMaxWidth()
//                    .padding(top = 8.dp),
//                horizontalArrangement = Arrangement.End
//            ) {
//                TextButton(onClick = onCancel) {
//                    Text("Cancel")
//                }
//                TextButton(
//                    onClick = { onAdd(title) },
//                    enabled = title.isNotBlank()
//                ) {
//                    Text("Add")
//                }
//            }
//        }
//    }
//}
//
//@Composable
//private fun CreateStackDialog(
//    onDismiss: () -> Unit,
//    onCreate: (String) -> Unit
//) {
//    var title by remember { mutableStateOf("") }
//
//    AlertDialog(
//        onDismissRequest = onDismiss,
//        title = { Text("Create New Stack") },
//        text = {
//            OutlinedTextField(
//                value = title,
//                onValueChange = { title = it },
//                label = { Text("Stack Title") },
//                singleLine = true,
//                modifier = Modifier.fillMaxWidth()
//            )
//        },
//        confirmButton = {
//            TextButton(
//                onClick = { onCreate(title) },
//                enabled = title.isNotBlank()
//            ) {
//                Text("Create")
//            }
//        },
//        dismissButton = {
//            TextButton(onClick = onDismiss) {
//                Text("Cancel")
//            }
//        }
//    )
//}
//
//@Composable
//private fun FilterDialog(
//    selectedLabels: Set<Long>,
//    selectedUsers: Set<String>,
//    allLabels: List<Label>,
//    allUsers: List<com.desarrollodroide.nextcloudapps.model.deck.Owner>,
//    onDismiss: () -> Unit,
//    onApplyFilter: (Set<Long>, Set<String>) -> Unit
//) {
//    var tempSelectedLabels by remember { mutableStateOf(selectedLabels) }
//    var tempSelectedUsers by remember { mutableStateOf(selectedUsers) }
//
//    AlertDialog(
//        onDismissRequest = onDismiss,
//        title = { Text("Filter Cards") },
//        text = {
//            Column {
//                Text(
//                    text = "Labels",
//                    style = MaterialTheme.typography.titleSmall,
//                    modifier = Modifier.padding(bottom = 8.dp)
//                )
//
//                allLabels.forEach { label ->
//                    Row(
//                        modifier = Modifier
//                            .fillMaxWidth()
//                            .clickable {
//                                tempSelectedLabels = if (label.id in tempSelectedLabels) {
//                                    tempSelectedLabels - label.id
//                                } else {
//                                    tempSelectedLabels + label.id
//                                }
//                            }
//                            .padding(vertical = 4.dp),
//                        verticalAlignment = Alignment.CenterVertically
//                    ) {
//                        Checkbox(
//                            checked = label.id in tempSelectedLabels,
//                            onCheckedChange = null
//                        )
//                        Spacer(modifier = Modifier.width(8.dp))
//                        LabelChip(label = label)
//                    }
//                }
//
//                Spacer(modifier = Modifier.height(16.dp))
//
//                Text(
//                    text = "Users",
//                    style = MaterialTheme.typography.titleSmall,
//                    modifier = Modifier.padding(bottom = 8.dp)
//                )
//
//                allUsers.forEach { user ->
//                    Row(
//                        modifier = Modifier
//                            .fillMaxWidth()
//                            .clickable {
//                                tempSelectedUsers = if (user.uid in tempSelectedUsers) {
//                                    tempSelectedUsers - user.uid
//                                } else {
//                                    tempSelectedUsers + user.uid
//                                }
//                            }
//                            .padding(vertical = 4.dp),
//                        verticalAlignment = Alignment.CenterVertically
//                    ) {
//                        Checkbox(
//                            checked = user.uid in tempSelectedUsers,
//                            onCheckedChange = null
//                        )
//                        Spacer(modifier = Modifier.width(8.dp))
//                        UserAvatar(
//                            displayName = user.displayname ?: user.uid,
//                            size = 24.dp
//                        )
//                        Spacer(modifier = Modifier.width(8.dp))
//                        Text(
//                            text = user.displayname ?: user.uid,
//                            style = MaterialTheme.typography.bodyMedium
//                        )
//                    }
//                }
//            }
//        },
//        confirmButton = {
//            TextButton(onClick = { onApplyFilter(tempSelectedLabels, tempSelectedUsers) }) {
//                Text("Apply")
//            }
//        },
//        dismissButton = {
//            TextButton(onClick = onDismiss) {
//                Text("Cancel")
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
//private fun formatDueDate(dueDate: String): String {
//    // TODO: Implement proper date formatting
//    return dueDate.take(10)
//}

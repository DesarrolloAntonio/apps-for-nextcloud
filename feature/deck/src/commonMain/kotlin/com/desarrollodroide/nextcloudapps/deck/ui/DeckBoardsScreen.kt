//package com.desarrollodroide.nextcloudapps.deck.ui
//
//import androidx.compose.foundation.background
//import androidx.compose.foundation.clickable
//import androidx.compose.foundation.layout.*
//import androidx.compose.foundation.lazy.LazyColumn
//import androidx.compose.foundation.lazy.items
//import androidx.compose.material.icons.Icons
//import androidx.compose.material.icons.filled.Add
//import androidx.compose.material.icons.filled.Refresh
//import androidx.compose.material3.*
//import androidx.compose.runtime.*
//import androidx.compose.ui.Alignment
//import androidx.compose.ui.Modifier
//import androidx.compose.ui.graphics.Color
//import androidx.compose.ui.text.font.FontWeight
//import androidx.compose.ui.unit.dp
//import com.desarrollodroide.nextcloudapps.deck.ui.utils.parseHexColor
//import com.desarrollodroide.nextcloudapps.deck.viewmodel.DeckBoardsViewModel
//import com.desarrollodroide.nextcloudapps.model.deck.Board
//import org.koin.compose.viewmodel.koinViewModel
//
//@OptIn(ExperimentalMaterial3Api::class)
//@Composable
//fun DeckBoardsScreen(
//    onBoardClick: (Board) -> Unit,
//    viewModel: DeckBoardsViewModel = koinViewModel()
//) {
//    val uiState by viewModel.uiState.collectAsState()
//    var showCreateDialog by remember { mutableStateOf(false) }
//
//    Scaffold(
//        topBar = {
//            TopAppBar(
//                title = { Text("Deck Boards") },
//                actions = {
//                    IconButton(onClick = viewModel::refresh) {
//                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
//                    }
//                }
//            )
//        },
//        floatingActionButton = {
//            FloatingActionButton(
//                onClick = { showCreateDialog = true }
//            ) {
//                Icon(Icons.Default.Add, contentDescription = "Create Board")
//            }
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
//                        onDismiss = viewModel::clearError,
//                        modifier = Modifier.align(Alignment.Center)
//                    )
//                }
//
//                uiState.boards.isEmpty() -> {
//                    Text(
//                        text = "No boards found",
//                        modifier = Modifier.align(Alignment.Center)
//                    )
//                }
//
//                else -> {
//                    BoardsList(
//                        boards = uiState.boards,
//                        onBoardClick = onBoardClick
//                    )
//                }
//            }
//        }
//    }
//
//    if (showCreateDialog) {
//        CreateBoardDialog(
//            onDismiss = { showCreateDialog = false },
//            onCreate = { title, color ->
//                viewModel.createBoard(title, color)
//                showCreateDialog = false
//            },
//            isCreating = uiState.isCreatingBoard
//        )
//    }
//}
//
//@Composable
//private fun BoardsList(
//    boards: List<Board>,
//    onBoardClick: (Board) -> Unit
//) {
//    LazyColumn(
//        modifier = Modifier.fillMaxSize(),
//        contentPadding = PaddingValues(16.dp),
//        verticalArrangement = Arrangement.spacedBy(8.dp)
//    ) {
//        items(boards) { board ->
//            BoardCard(
//                board = board,
//                onClick = { onBoardClick(board) }
//            )
//        }
//    }
//}
//
//@Composable
//private fun BoardCard(
//    board: Board,
//    onClick: () -> Unit
//) {
//    Card(
//        modifier = Modifier
//            .fillMaxWidth()
//            .clickable { onClick() },
//        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
//    ) {
//        Row(
//            modifier = Modifier
//                .fillMaxWidth()
//                .padding(16.dp),
//            verticalAlignment = Alignment.CenterVertically
//        ) {
//            Box(
//                modifier = Modifier
//                    .size(48.dp)
//                    .background(
//                        color = parseHexColor(board.color),
//                        shape = MaterialTheme.shapes.small
//                    )
//            )
//
//            Spacer(modifier = Modifier.width(16.dp))
//
//            Column(modifier = Modifier.weight(1f)) {
//                Text(
//                    text = board.title,
//                    style = MaterialTheme.typography.titleMedium,
//                    fontWeight = FontWeight.Bold
//                )
//
//                if (board.owner.displayname != null) {
//                    Text(
//                        text = "Owner: ${board.owner.displayname}",
//                        style = MaterialTheme.typography.bodySmall,
//                        color = MaterialTheme.colorScheme.onSurfaceVariant
//                    )
//                }
//
//                if (board.archived) {
//                    Text(
//                        text = "Archived",
//                        style = MaterialTheme.typography.labelSmall,
//                        color = MaterialTheme.colorScheme.error
//                    )
//                }
//            }
//        }
//    }
//}
//
//@OptIn(ExperimentalMaterial3Api::class)
//@Composable
//private fun CreateBoardDialog(
//    onDismiss: () -> Unit,
//    onCreate: (String, String) -> Unit,
//    isCreating: Boolean
//) {
//    var title by remember { mutableStateOf("") }
//    var color by remember { mutableStateOf("0082C9") }
//
//    AlertDialog(
//        onDismissRequest = onDismiss,
//        title = { Text("Create New Board") },
//        text = {
//            Column {
//                OutlinedTextField(
//                    value = title,
//                    onValueChange = { title = it },
//                    label = { Text("Board Title") },
//                    singleLine = true,
//                    modifier = Modifier.fillMaxWidth()
//                )
//
//                Spacer(modifier = Modifier.height(16.dp))
//
//                OutlinedTextField(
//                    value = color,
//                    onValueChange = { color = it },
//                    label = { Text("Color (Hex)") },
//                    singleLine = true,
//                    modifier = Modifier.fillMaxWidth(),
//                    supportingText = { Text("6-character hex color without #") }
//                )
//
//                Spacer(modifier = Modifier.height(8.dp))
//
//                Box(
//                    modifier = Modifier
//                        .fillMaxWidth()
//                        .height(48.dp)
//                        .background(
//                            color = try {
//                                parseHexColor(color)
//                            } catch (e: Exception) {
//                                MaterialTheme.colorScheme.surface
//                            },
//                            shape = MaterialTheme.shapes.small
//                        )
//                )
//            }
//        },
//        confirmButton = {
//            TextButton(
//                onClick = { onCreate(title, color) },
//                enabled = title.isNotBlank() && color.length == 6 && !isCreating
//            ) {
//                if (isCreating) {
//                    CircularProgressIndicator(
//                        modifier = Modifier.size(16.dp),
//                        strokeWidth = 2.dp
//                    )
//                } else {
//                    Text("Create")
//                }
//            }
//        },
//        dismissButton = {
//            TextButton(
//                onClick = onDismiss,
//                enabled = !isCreating
//            ) {
//                Text("Cancel")
//            }
//        }
//    )
//}
//
//@Composable
//private fun ErrorMessage(
//    message: String,
//    onDismiss: () -> Unit,
//    modifier: Modifier = Modifier
//) {
//    Card(
//        modifier = modifier.padding(16.dp),
//        colors = CardDefaults.cardColors(
//            containerColor = MaterialTheme.colorScheme.errorContainer
//        )
//    ) {
//        Column(
//            modifier = Modifier.padding(16.dp),
//            horizontalAlignment = Alignment.CenterHorizontally
//        ) {
//            Text(
//                text = "Error",
//                style = MaterialTheme.typography.titleMedium,
//                color = MaterialTheme.colorScheme.onErrorContainer
//            )
//
//            Spacer(modifier = Modifier.height(8.dp))
//
//            Text(
//                text = message,
//                style = MaterialTheme.typography.bodyMedium,
//                color = MaterialTheme.colorScheme.onErrorContainer
//            )
//
//            Spacer(modifier = Modifier.height(16.dp))
//
//            TextButton(onClick = onDismiss) {
//                Text("Dismiss")
//            }
//        }
//    }
//}

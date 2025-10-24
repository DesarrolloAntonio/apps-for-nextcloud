package com.desarrollodroide.nextcloudapps.feature.deck.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.ShareTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardsListViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.GradientBackground
import com.desarrollodroide.nextcloudapps.feature.ui.components.BottomGradientBackground
import com.desarrollodroide.nextcloudapps.model.deck.AclRule
import com.desarrollodroide.nextcloudapps.model.deck.Board
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.koinInject

@Composable
fun BoardDetailsScreen(
    board: Board,
    onBackClick: () -> Unit
) {
    val viewModel: BoardsListViewModel = koinInject()
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(board.id) {
        viewModel.selectBoard(board.id)
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.clearSelectedBoard()
        }
    }

    val currentBoard = uiState.selectedBoard

    if (currentBoard == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
        return
    }

    BoardDetailsContent(
        board = currentBoard,
        onBackClick = onBackClick,
        onShareWithUser = { userName ->
            viewModel.shareBoard(board.id, userName)
        },
        onRemoveUser = { acl ->
            viewModel.removeUserFromBoard(board.id, acl.id)
        },
        onUpdatePermissions = { acl, canEdit, canShare, canManage ->
            viewModel.updateBoardPermissions(board.id, acl.id, canEdit, canShare, canManage)
        },
        onTransferOwnership = { acl ->
            viewModel.transferBoardOwnership(board.id, acl.participant.uid)
        },
        onDeleteLabel = { /* TODO */ },
        onRestoreItem = { /* TODO */ },
        searchedUsers = uiState.searchedUsers,
        onSearchUsers = { query ->
            viewModel.searchUsers(query)
        },
        onClearSearch = {
            viewModel.clearUserSearch()
        },
        isSearchingUsers = uiState.isSearchingUsers
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BoardDetailsContent(
    board: Board,
    onBackClick: () -> Unit,
    onShareWithUser: (String) -> Unit,
    onRemoveUser: (AclRule) -> Unit,
    onUpdatePermissions: (AclRule, Boolean, Boolean, Boolean) -> Unit,
    onTransferOwnership: (AclRule) -> Unit,
    onDeleteLabel: (String) -> Unit,
    onRestoreItem: (Int) -> Unit,
    searchedUsers: List<com.desarrollodroide.nextcloudapps.model.User>,
    onSearchUsers: (String) -> Unit,
    onClearSearch: () -> Unit,
    isSearchingUsers: Boolean
) {
    var selectedTabIndex by remember { mutableStateOf(0) }
    val tabs = listOf("Share", "Labels", "Deleted items", "Activity")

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
                        Text(
                            text = board.title,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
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
                // Tab Row
                TabRow(
                    selectedTabIndex = selectedTabIndex,
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTabIndex == index,
                            onClick = { selectedTabIndex = index },
                            text = {
                                Text(
                                    text = title,
                                    fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            icon = {
                                when (index) {
                                    0 -> Icon(
                                        Icons.Default.Share,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )

                                    1 -> Icon(
                                        Icons.AutoMirrored.Filled.Label,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )

                                    2 -> Icon(
                                        Icons.Default.Delete,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )

                                    3 -> Icon(
                                        Icons.Default.History,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        )
                    }
                }

                // Tab Content
                when (selectedTabIndex) {
                    0 -> ShareTabContent(
                        board = board,
                        onShareWithUser = onShareWithUser,
                        onRemoveUser = onRemoveUser,
                        onUpdatePermissions = onUpdatePermissions,
                        onTransferOwnership = onTransferOwnership,
                        searchedUsers = searchedUsers,
                        onSearchUsers = onSearchUsers,
                        onClearSearch = onClearSearch,
                        isSearchingUsers = isSearchingUsers
                    )

                    1 -> LabelsTabContent(
                        onDeleteLabel = onDeleteLabel
                    )

                    2 -> DeletedItemsTabContent(
                        onRestoreItem = onRestoreItem
                    )

                    3 -> ActivityTabContent()
                }
            }
        }
    }
}

@Composable
private fun LabelsTabContent(
    onDeleteLabel: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Empty state for now
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Label,
                    contentDescription = null,
                    modifier = Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "No labels yet",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DeletedItemsTabContent(
    onRestoreItem: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Empty state for now
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "No deleted items",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ActivityTabContent() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Empty state for now
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    modifier = Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "No activity yet",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Preview
@Composable
fun BoardDetailsContentPreview() {
    MaterialTheme {
        BoardDetailsContent(
            board = DeckPreviewData.sampleBoard,
            onBackClick = {},
            onShareWithUser = {},
            onRemoveUser = {},
            onUpdatePermissions = { _, _, _, _ -> },
            onTransferOwnership = {},
            onDeleteLabel = {},
            onRestoreItem = {},
            searchedUsers = emptyList(),
            onSearchUsers = {},
            onClearSearch = {},
            isSearchingUsers = false
        )
    }
}
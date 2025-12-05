package com.desarrollodroide.nextcloudapps.feature.deck.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.*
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
        viewModel.initializeSelectedBoard(board)
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.clearSelectedBoard()
        }
    }

    val currentBoard = uiState.selectedBoard ?: board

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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        GradientBackground()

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
                                Icons.Outlined.Share,
                                contentDescription = "Share",
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    )
                    Tab(
                        selected = selectedTabIndex == 1,
                        onClick = { selectedTabIndex = 1 },
                        icon = {
                            Icon(
                                Icons.AutoMirrored.Outlined.Label,
                                contentDescription = "Labels",
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    )
                    Tab(
                        selected = selectedTabIndex == 2,
                        onClick = { selectedTabIndex = 2 },
                        icon = {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = "Deleted items",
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
                    imageVector = Icons.AutoMirrored.Outlined.Label,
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
                    imageVector = Icons.Outlined.Delete,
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
                    imageVector = Icons.Outlined.History,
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
package com.desarrollodroide.nextcloudapps.feature.deck.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.ActivityTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.LabelsTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.ShareTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardsListViewModel
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.feature.ui.components.GradientBackground
import com.desarrollodroide.nextcloudapps.feature.ui.components.BottomGradientBackground
import com.desarrollodroide.nextcloudapps.model.deck.AclRule
import com.desarrollodroide.nextcloudapps.model.deck.Board
import androidx.compose.ui.tooling.preview.Preview
import org.koin.compose.koinInject

@Composable
fun BoardDetailsScreen(
    board: Board,
    onBackClick: () -> Unit
) {
    val viewModel: BoardsListViewModel = koinInject()
    val uiState by viewModel.uiState.collectAsState()
    val boardActivities by viewModel.boardActivities.collectAsState()
    val isLoadingActivities by viewModel.isLoadingActivities.collectAsState()
    // Errors from share/remove/permission actions only — NOT background load
    // failures (those go to uiState.error), so the dialog doesn't pop just from
    // opening this screen while offline.
    val actionError by viewModel.actionError.collectAsState()

    LaunchedEffect(board.id) {
        viewModel.initializeSelectedBoard(board)
        viewModel.loadBoardActivity(board.id)
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.clearSelectedBoard()
            viewModel.clearBoardActivity()
            viewModel.clearUserSearch()
            viewModel.clearError()
            viewModel.clearActionError()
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
        onCreateLabel = { title, color ->
            viewModel.createLabel(board.id, title, color)
        },
        onUpdateLabel = { labelId, title, color ->
            viewModel.updateLabel(board.id, labelId, title, color)
        },
        onDeleteLabel = { labelId ->
            viewModel.deleteLabel(board.id, labelId)
        },
        searchedUsers = uiState.searchedUsers,
        onSearchUsers = { query ->
            viewModel.searchUsers(query)
        },
        onClearSearch = {
            viewModel.clearUserSearch()
        },
        isSearchingUsers = uiState.isSearchingUsers,
        activities = boardActivities,
        isLoadingActivities = isLoadingActivities
    )

    // Surface failures from share / remove-user / permission ops. The repo now
    // propagates these (A2) and the ViewModel puts them in actionError, but
    // nothing on this screen showed them — so a failed share/remove looked like
    // it had worked. Only action errors trigger this (not background loads).
    actionError?.let { errorMessage ->
        AlertDialog(
            onDismissRequest = { viewModel.clearActionError() },
            confirmButton = {
                TextButton(onClick = { viewModel.clearActionError() }) {
                    Text("OK")
                }
            },
            title = { Text("Couldn't complete the action") },
            text = { Text(errorMessage) }
        )
    }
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
    onCreateLabel: (title: String, color: String) -> Unit,
    onUpdateLabel: (labelId: Int, title: String, color: String) -> Unit,
    onDeleteLabel: (labelId: Int) -> Unit,
    searchedUsers: List<com.desarrollodroide.nextcloudapps.model.User>,
    onSearchUsers: (String) -> Unit,
    onClearSearch: () -> Unit,
    isSearchingUsers: Boolean,
    activities: List<Activity>,
    isLoadingActivities: Boolean
) {
    var selectedTabIndex by remember { mutableStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Sin `GradientBackground()`: el degradado pintaba la página de rosa pálido arriba a
        // melocotón abajo, y con la paleta terracota eso se sumaba al tinte de las superficies —
        // dos tintes encima del otro. El lienzo pinta `surface` plano. (En News ya se había
        // quitado por lo mismo: «to avoid double-tinting».)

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
                                Icons.Outlined.LocalOffer,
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
                        labels = board.labels,
                        canManage = board.permissions.manage,
                        onCreateLabel = onCreateLabel,
                        onUpdateLabel = onUpdateLabel,
                        onDeleteLabel = onDeleteLabel
                    )

                    2 -> ActivityTabContent(
                        activities = activities,
                        isLoading = isLoadingActivities
                    )
                }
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
            onCreateLabel = { _, _ -> },
            onUpdateLabel = { _, _, _ -> },
            onDeleteLabel = {},
            searchedUsers = emptyList(),
            onSearchUsers = {},
            onClearSearch = {},
            isSearchingUsers = false,
            activities = emptyList(),
            isLoadingActivities = false
        )
    }
}

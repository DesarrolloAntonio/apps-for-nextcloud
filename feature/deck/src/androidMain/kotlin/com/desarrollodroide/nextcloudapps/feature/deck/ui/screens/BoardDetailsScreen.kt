package com.desarrollodroide.nextcloudapps.feature.deck.ui.screens

import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.ActivityTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.LabelsTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.ShareTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardsListViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.User
import com.desarrollodroide.nextcloudapps.model.deck.AclRule
import com.desarrollodroide.nextcloudapps.model.deck.Board
import androidx.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.ui.R as UiR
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
    val sessionUseCase: SessionUseCase = koinInject()
    val currentUserId = remember { sessionUseCase.currentSessionInfo()?.username }

    BoardDetailsContent(
        board = currentBoard,
        onBackClick = onBackClick,
        onShareWithUser = { participant ->
            viewModel.shareBoard(board.id, participant)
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
        isOwner = currentBoard.owner.uid == currentUserId,
        lastActionFailed = actionError != null,
        activities = boardActivities,
        isLoadingActivities = isLoadingActivities
    )

    actionError?.let { errorMessage ->
        AlertDialog(
            onDismissRequest = { viewModel.clearActionError() },
            confirmButton = {
                TextButton(onClick = { viewModel.clearActionError() }) {
                    Text(stringResource(R.string.deck_ok))
                }
            },
            title = { Text(stringResource(R.string.deck_couldnt_complete_the_action)) },
            text = { Text(errorMessage.asString()) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BoardDetailsContent(
    board: Board,
    onBackClick: () -> Unit,
    onShareWithUser: (User) -> Unit,
    onRemoveUser: (AclRule) -> Unit,
    onUpdatePermissions: (AclRule, Boolean, Boolean, Boolean) -> Unit,
    onTransferOwnership: (AclRule) -> Unit,
    onCreateLabel: (title: String, color: String) -> Unit,
    onUpdateLabel: (labelId: Int, title: String, color: String) -> Unit,
    onDeleteLabel: (labelId: Int) -> Unit,
    searchedUsers: List<User>,
    onSearchUsers: (String) -> Unit,
    onClearSearch: () -> Unit,
    isSearchingUsers: Boolean,
    isOwner: Boolean,
    lastActionFailed: Boolean,
    activities: List<Activity>,
    isLoadingActivities: Boolean
) {
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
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
                                contentDescription = stringResource(UiR.string.common_back),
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
                SecondaryTabRow(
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
                                contentDescription = stringResource(UiR.string.common_share),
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
                                contentDescription = stringResource(R.string.deck_labels),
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
                                contentDescription = stringResource(R.string.deck_activity),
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
                        isSearchingUsers = isSearchingUsers,
                        isOwner = isOwner,
                        lastActionFailed = lastActionFailed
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
            isOwner = true,
            lastActionFailed = false,
            activities = emptyList(),
            isLoadingActivities = false
        )
    }
}

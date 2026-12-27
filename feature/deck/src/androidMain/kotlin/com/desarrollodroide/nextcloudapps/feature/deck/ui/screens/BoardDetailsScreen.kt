package com.desarrollodroide.nextcloudapps.feature.deck.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.LocalDeckSession
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.ActivityTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.BoardShareActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.LabelActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.LabelsTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.NoBoardShareActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.NoLabelActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.PeopleSearch
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.ShareTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.TabItems
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardsListViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * The details of a board.
 *
 * @param isOwner the board is mine.
 * @param actionError why the last thing that was done here could not be done. Not what fails in the background, or it
 *   would pop up just from opening the screen offline.
 */
data class BoardDetailsState(
    val board: Board,
    val isOwner: Boolean,
    val search: PeopleSearch = PeopleSearch(),
    val activity: TabItems<Activity> = TabItems(),
    val actionError: UiText? = null
)

/** What can be done in the details of a board. */
data class BoardDetailsActions(
    val people: BoardShareActions,
    val labels: LabelActions,
    val onErrorShown: () -> Unit
)

/** @param board as it is in the list, until the one with all its details arrives. */
@Composable
fun BoardDetailsRoute(board: Board, viewModel: BoardsListViewModel, onBackClick: () -> Unit) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val activities by viewModel.boardActivities.collectAsStateWithLifecycle()
    val isLoadingActivities by viewModel.isLoadingActivities.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()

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

    val current = uiState.selectedBoard ?: board
    BoardDetailsScreen(
        state = BoardDetailsState(
            board = current,
            isOwner = current.owner.uid == LocalDeckSession.current.userId,
            search = PeopleSearch(uiState.searchedUsers, uiState.isSearchingUsers),
            activity = TabItems(activities, isLoadingActivities),
            actionError = actionError
        ),
        actions = boardDetailsActions(board.id, viewModel),
        onBackClick = onBackClick
    )
}

@Composable
private fun boardDetailsActions(boardId: Int, viewModel: BoardsListViewModel) = BoardDetailsActions(
    people = BoardShareActions(
        onShare = { viewModel.shareBoard(boardId, it) },
        onRemove = { viewModel.removeUserFromBoard(boardId, it.id) },
        onUpdatePermissions = {
            viewModel.updateBoardPermissions(
                boardId = boardId,
                aclId = it.id,
                canEdit = it.permissionEdit,
                canShare = it.permissionShare,
                canManage = it.permissionManage
            )
        },
        onTransfer = { viewModel.transferBoardOwnership(boardId, it.participant.uid) },
        onSearch = viewModel::searchUsers,
        onClearSearch = viewModel::clearUserSearch
    ),
    labels = LabelActions(
        onCreate = { title, color -> viewModel.createLabel(boardId, title, color) },
        onUpdate = { labelId, title, color -> viewModel.updateLabel(boardId, labelId, title, color) },
        onDelete = { viewModel.deleteLabel(boardId, it) }
    ),
    onErrorShown = viewModel::clearActionError
)

private enum class BoardDetailsTab(@param:StringRes val label: Int, val icon: ImageVector) {
    SHARE(UiR.string.common_share, Icons.Outlined.Share),
    LABELS(R.string.deck_labels, Icons.Outlined.LocalOffer),
    ACTIVITY(R.string.deck_activity, Icons.Outlined.Bolt)
}

/** Who is on a board, its labels and what has been done in it. */
@Composable
fun BoardDetailsScreen(state: BoardDetailsState, actions: BoardDetailsActions, onBackClick: () -> Unit) {
    val board = state.board
    var tab by rememberSaveable { mutableStateOf(BoardDetailsTab.SHARE) }

    // Not an `AppPane`: it would leave the content under the bars at the sides of a phone lying down.
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { BoardDetailsBar(board.title, onBackClick) }
    ) { insets ->
        Column(modifier = Modifier.fillMaxSize().padding(insets)) {
            BoardDetailsTabs(selected = tab, onSelect = { tab = it })
            when (tab) {
                BoardDetailsTab.SHARE -> ShareTabContent(
                    board = board,
                    search = state.search,
                    isOwner = state.isOwner,
                    lastActionFailed = state.actionError != null,
                    actions = actions.people
                )
                BoardDetailsTab.LABELS -> LabelsTabContent(board.labels, board.permissions.manage, actions.labels)
                BoardDetailsTab.ACTIVITY -> ActivityTabContent(state.activity)
            }
        }
    }

    state.actionError?.let { ActionErrorDialog(it, onDismiss = actions.onErrorShown) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BoardDetailsBar(title: String, onBackClick: () -> Unit) {
    TopAppBar(
        title = {
            Text(text = title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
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
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BoardDetailsTabs(selected: BoardDetailsTab, onSelect: (BoardDetailsTab) -> Unit) {
    SecondaryTabRow(
        selectedTabIndex = selected.ordinal,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        BoardDetailsTab.entries.forEach { tab ->
            Tab(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                icon = {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = stringResource(tab.label),
                        modifier = Modifier.size(22.dp)
                    )
                }
            )
        }
    }
}

@Composable
private fun ActionErrorDialog(error: UiText, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.deck_ok)) }
        },
        title = { Text(stringResource(R.string.deck_couldnt_complete_the_action)) },
        text = { Text(error.asString()) }
    )
}

@Composable
private fun ScreenPreview(state: BoardDetailsState) {
    AppTheme {
        BoardDetailsScreen(
            state = state,
            actions = BoardDetailsActions(NoBoardShareActions, NoLabelActions, onErrorShown = {}),
            onBackClick = {}
        )
    }
}

private val previewBoard = BoardDetailsState(
    board = DeckPreviewData.sampleBoard.let { it.copy(permissions = it.permissions.copy(manage = true)) },
    isOwner = true
)

@ThemePreviews
@Composable
private fun BoardDetailsPreview() = ScreenPreview(previewBoard)

@ThemePreviews
@Composable
private fun BoardDetailsErrorPreview() =
    ScreenPreview(previewBoard.copy(actionError = UiMessage.BOARD_NOT_TRANSFERRED.text()))

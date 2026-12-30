package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ViewKanban
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.PendingSyncActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.DeckUiState
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.activeBoards
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardsListViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.MissingAppContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberAppMissing
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import java.io.Serializable
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** What the detail pane can have. The navigator keeps it when the system closes the app, so it has to be saved. */
sealed interface DeckDetail : Serializable {
    data class Board(val boardId: Int) : DeckDetail
    data object Upcoming : DeckDetail
}

/**
 * Adaptive screen for Deck that provides a list-detail layout on tablets.
 * - Left pane: List of boards
 * - Right pane: BoardWorkspace (stacks/cards) with navigation to CardDetails
 *
 * On phones/compact screens, Material 3 Adaptive automatically handles
 * full-screen navigation between list and detail.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun DeckAdaptiveScreen(
    boardsListViewModel: BoardsListViewModel,
    onBackClick: () -> Unit,
    onBoardDetailsClick: (Int) -> Unit
) {
    val uiState by boardsListViewModel.uiState.collectAsStateWithLifecycle()
    val pendingCount by boardsListViewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val pendingItems by boardsListViewModel.pendingSyncItems.collectAsStateWithLifecycle()

    val checkAgain = boardsListViewModel::refresh
    val isChecking = uiState.isLoading || uiState.isRefreshing
    if (rememberAppMissing(uiState.isAppMissing, isChecking, checkAgain)) {
        MissingAppContent(
            appName = stringResource(UiR.string.common_deck),
            storeId = "deck",
            icon = Icons.Filled.ViewKanban,
            accent = ExpressiveAccent.Coral,
            isChecking = isChecking,
            onCheckAgain = checkAgain,
            onBackClick = onBackClick
        )
        return
    }

    val windowAdaptiveInfo = currentWindowAdaptiveInfo()
    val navigator = rememberListDetailPaneScaffoldNavigator<DeckDetail>(
        scaffoldDirective = calculatePaneScaffoldDirective(windowAdaptiveInfo)
    )
    val scope = rememberCoroutineScope()
    val open = navigator.currentDestination?.contentKey

    // The open card, saved in the Bundle and here, outside the panes. The inner `NavHost` of the detail pane is
    // recreated when the width changes (rotating a phone can go past 840 dp and switch to two panes), and the card
    // would be lost with it.
    var openCardId by rememberSaveable { mutableStateOf<Int?>(null) }

    // To close the card when the board changes. With both panes visible the board is changed from the sidebar without
    // going through Back, which is what clears the id. If it stayed set, going back to the previous board would open
    // that card by itself. `null` at the start so the card restored after a recreation is not closed.
    var previousBoardId by rememberSaveable { mutableStateOf<Int?>(null) }

    // Whether both panes are visible. It uses WindowSizeClass directly instead of scaffoldValue to avoid state
    // inconsistencies.
    //
    // The EXPANDED breakpoint is 840dp, the two-pane threshold of the default calculatePaneScaffoldDirective: only
    // tablet landscape and desktop. Tablet portrait (~800dp) stays single-pane, so it does not jump straight to the
    // detail.
    val isExpanded = windowAdaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND
    )

    // With both panes in view the first board opens by itself. On a phone it would skip the list.
    val firstBoard = uiState.activeBoards.firstOrNull()
    LaunchedEffect(firstBoard, isExpanded) {
        if (isExpanded && navigator.currentDestination?.contentKey == null && firstBoard != null) {
            navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, DeckDetail.Board(firstBoard.id))
        }
    }

    val openDetail = { detail: DeckDetail ->
        scope.launch { navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, detail) }
        Unit
    }
    val backToList = {
        scope.launch { navigator.navigateBack() }
        Unit
    }

    NavigableListDetailPaneScaffold(
        navigator = navigator,
        defaultBackBehavior = BackNavigationBehavior.PopUntilScaffoldValueChange,
        listPane = {
            AnimatedPane {
                BoardListPaneContent(
                    state = uiState,
                    actions = boardListActions(boardsListViewModel, openDetail, onBoardDetailsClick),
                    pendingCount = pendingCount,
                    pendingItems = pendingItems,
                    open = open,
                    isExpanded = isExpanded,
                    onBackClick = onBackClick
                )
            }
        },
        detailPane = {
            AnimatedPane {
                when (open) {
                    is DeckDetail.Board -> if (uiState.mayHave(open.boardId)) {
                        LaunchedEffect(open.boardId) {
                            if (previousBoardId != null && previousBoardId != open.boardId) openCardId = null
                            previousBoardId = open.boardId
                        }
                        BoardDetailPaneContent(
                            boardId = open.boardId,
                            // The same instance for every board (a Koin `single`).
                            viewModel = koinInject(),
                            isExpanded = isExpanded,
                            openCardId = openCardId,
                            onOpenCard = { openCardId = it },
                            onCloseCard = { openCardId = null },
                            onBackToList = backToList,
                            onBoardDetailsClick = onBoardDetailsClick
                        )
                    } else {
                        // The "choose a board" state invites the only thing the user can do.
                        EmptyDeckDetailPane()
                    }
                    DeckDetail.Upcoming -> UpcomingCardsRoute(
                        viewModel = koinViewModel(),
                        onBackClick = backToList.takeIf { !isExpanded }
                    )
                    null -> if (isExpanded) EmptyDeckDetailPane()
                }
            }
        }
    )
}

/**
 * The selected board may be gone: deleted from another device, or its owner removed you from the share.
 *
 * Without any board they are still loading, which is not the same as "no longer there": the pane would flicker to empty
 * on every start.
 */
private fun DeckUiState.mayHave(boardId: Int): Boolean = boards.isEmpty() || boards.any { it.id == boardId }

@Composable
private fun boardListActions(
    viewModel: BoardsListViewModel,
    onOpen: (DeckDetail) -> Unit,
    onBoardDetailsClick: (Int) -> Unit
) = BoardListActions(
    onQueryChange = viewModel::updateSearchQuery,
    onToggleArchived = viewModel::toggleShowArchived,
    onRefresh = viewModel::refresh,
    onErrorShown = viewModel::clearError,
    onBoardClick = { onOpen(DeckDetail.Board(it)) },
    onBoardDetailsClick = onBoardDetailsClick,
    onUpcomingClick = { onOpen(DeckDetail.Upcoming) },
    boards = BoardEditActions(
        onCreate = viewModel::createNewBoard,
        onRename = viewModel::updateBoardTitle,
        onClone = viewModel::cloneBoard,
        onArchive = viewModel::archiveBoard,
        onUnarchive = viewModel::unarchiveBoard,
        onDelete = viewModel::deleteBoard
    ),
    pending = PendingSyncActions(onSyncAll = viewModel::syncAll, onDiscard = viewModel::discardPendingOperation)
)

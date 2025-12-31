package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.activity.compose.BackHandler
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.PendingSyncItem
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.getIconForType
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardsListViewModel
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * Adaptive screen for Deck that provides a list-detail layout on tablets.
 * - Left pane: List of boards
 * - Right pane: BoardWorkspace (stacks/cards) with navigation to CardDetails
 *
 * On phones/compact screens, Material 3 Adaptive automatically handles
 * full-screen navigation between list and detail.
 *
 * @param boardsListViewModel ViewModel for the boards list
 * @param onBackClick Callback when back is pressed from the list
 * @param onBoardDetailsClick Callback when board details is requested
 * @param onUpcomingCardsClick Callback when upcoming cards is clicked
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun DeckAdaptiveScreen(
    boardsListViewModel: BoardsListViewModel,
    onBackClick: () -> Unit,
    onBoardDetailsClick: (Int) -> Unit,
    onUpcomingCardsClick: () -> Unit
) {
    val uiState by boardsListViewModel.uiState.collectAsStateWithLifecycle()
    val pendingSyncCount by boardsListViewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val pendingSyncOperations by boardsListViewModel.pendingSyncItems.collectAsStateWithLifecycle()

    // Convert PendingSyncOperation to PendingSyncItem
    val pendingSyncItems = remember(pendingSyncOperations) {
        pendingSyncOperations.map { operation ->
            PendingSyncItem(
                type = operation.type,
                title = operation.title,
                description = operation.description,
                icon = getIconForType(operation.type)
            )
        }
    }

    // Create set of board IDs that have pending sync
    val boardsWithPendingSync = remember(pendingSyncOperations) {
        pendingSyncOperations
            .filter { it.type.name.startsWith("BOARD_") }
            .map { it.entityId }
            .toSet()
    }

    // Navigator for the list-detail scaffold
    val navigator = rememberListDetailPaneScaffoldNavigator<Int>()
    val scope = rememberCoroutineScope()

    // Check if we're in expanded mode (tablet) where both panes are visible
    val isExpanded = navigator.scaffoldValue[ListDetailPaneScaffoldRole.Detail] == PaneAdaptedValue.Expanded

    // Get the first active (non-archived) board for auto-selection
    // Apply the same filtering as BoardListContent to ensure consistency
    val firstActiveBoard = remember(uiState.boards, uiState.searchQuery) {
        val filteredBoards = if (uiState.searchQuery.isBlank()) {
            uiState.boards
        } else {
            uiState.boards.filter { board ->
                board.title.contains(uiState.searchQuery, ignoreCase = true)
            }
        }
        filteredBoards.firstOrNull { !it.archived }
    }

    // Auto-select first ACTIVE board ONLY in expanded mode (tablets)
    // On phones, we don't want to auto-navigate to the detail pane
    LaunchedEffect(firstActiveBoard, isExpanded) {
        if (isExpanded && navigator.currentDestination?.contentKey == null && firstActiveBoard != null) {
            navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, firstActiveBoard.id)
        }
    }

    // Handle back navigation
    BackHandler(navigator.canNavigateBack()) {
        scope.launch { navigator.navigateBack() }
    }

    NavigableListDetailPaneScaffold(
        navigator = navigator,
        listPane = {
            AnimatedPane {
                BoardListPaneContent(
                    boards = uiState.boards,
                    searchQuery = uiState.searchQuery,
                    isLoading = uiState.isLoading,
                    error = uiState.error,
                    showArchived = uiState.showArchived,
                    pendingSyncCount = pendingSyncCount,
                    boardsWithPendingSync = boardsWithPendingSync,
                    pendingSyncItems = pendingSyncItems,
                    selectedBoardId = navigator.currentDestination?.contentKey,
                    onSearchQueryChange = { boardsListViewModel.updateSearchQuery(it) },
                    onToggleShowArchived = { boardsListViewModel.toggleShowArchived() },
                    onBoardClick = { boardId ->
                        scope.launch {
                            navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, boardId)
                        }
                    },
                    onBackClick = onBackClick,
                    onUpcomingCardsClick = onUpcomingCardsClick,
                    onBoardDetailsClick = onBoardDetailsClick,
                    onCreateBoard = { title, color ->
                        boardsListViewModel.createNewBoard(title, color)
                    },
                    onEditBoard = { boardId, newTitle ->
                        boardsListViewModel.updateBoardTitle(boardId, newTitle)
                    },
                    onCloneBoard = { boardId, options ->
                        boardsListViewModel.cloneBoard(boardId, options)
                    },
                    onArchiveBoard = { boardId ->
                        boardsListViewModel.archiveBoard(boardId)
                    },
                    onUnarchiveBoard = { boardId ->
                        boardsListViewModel.unarchiveBoard(boardId)
                    },
                    onDeleteBoard = { boardId ->
                        boardsListViewModel.deleteBoard(boardId)
                    },
                    onSyncPendingClick = { showSheet -> /* handled internally */ },
                    onSyncAll = { boardsListViewModel.syncAll() },
                    onRefresh = { boardsListViewModel.loadBoards() },
                    onErrorShown = { boardsListViewModel.clearError() }
                )
            }
        },
        detailPane = {
            AnimatedPane {
                navigator.currentDestination?.contentKey?.let { boardId ->
                    // Get or create the BoardContentViewModel for this board
                    val boardContentViewModel: BoardContentViewModel = koinInject()

                    BoardDetailPaneContent(
                        boardId = boardId,
                        boardContentViewModel = boardContentViewModel,
                        onBackToList = {
                            scope.launch { navigator.navigateBack() }
                        }
                    )
                } ?: run {
                    // Empty state when no board is selected
                    EmptyDetailPane()
                }
            }
        }
    )
}

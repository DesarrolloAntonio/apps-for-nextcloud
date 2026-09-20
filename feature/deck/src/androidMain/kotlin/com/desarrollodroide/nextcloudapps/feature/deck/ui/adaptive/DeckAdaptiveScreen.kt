package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import android.os.Parcel
import android.os.Parcelable
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.window.core.layout.WindowSizeClass
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardsListViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.UpcomingCardsViewModel
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * Represents the content shown in the detail pane.
 * Must be Parcelable to work with NavigableListDetailPaneScaffold's state saving.
 */
sealed class DetailPaneContent : Parcelable {

    data class Board(val boardId: Int) : DetailPaneContent() {
        override fun writeToParcel(parcel: Parcel, flags: Int) {
            parcel.writeInt(0) // Type indicator for Board
            parcel.writeInt(boardId)
        }

        override fun describeContents(): Int = 0
    }

    data object UpcomingCards : DetailPaneContent() {
        override fun writeToParcel(parcel: Parcel, flags: Int) {
            parcel.writeInt(1) // Type indicator for UpcomingCards
        }

        override fun describeContents(): Int = 0
    }

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<DetailPaneContent> = object : Parcelable.Creator<DetailPaneContent> {
            override fun createFromParcel(parcel: Parcel): DetailPaneContent {
                return when (parcel.readInt()) {
                    0 -> Board(parcel.readInt())
                    1 -> UpcomingCards
                    else -> throw IllegalArgumentException("Unknown DetailPaneContent type")
                }
            }

            override fun newArray(size: Int): Array<DetailPaneContent?> = arrayOfNulls(size)
        }
    }
}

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
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun DeckAdaptiveScreen(
    boardsListViewModel: BoardsListViewModel,
    onBackClick: () -> Unit,
    onBoardDetailsClick: (Int) -> Unit
) {
    val uiState by boardsListViewModel.uiState.collectAsStateWithLifecycle()
    val pendingSyncCount by boardsListViewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val pendingSyncOperations by boardsListViewModel.pendingSyncItems.collectAsStateWithLifecycle()

    // Create set of board IDs that have pending sync
    val boardsWithPendingSync = remember(pendingSyncOperations) {
        pendingSyncOperations
            .filter { it.type.name.startsWith("BOARD_") }
            .map { it.entityId }
            .toSet()
    }

    // Get current window adaptive info for proper scaffold directive calculation
    val windowAdaptiveInfo = currentWindowAdaptiveInfo()

    // Navigator for the list-detail scaffold with explicit scaffold directive
    // This ensures the scaffold correctly calculates single vs dual pane mode
    val navigator = rememberListDetailPaneScaffoldNavigator<DetailPaneContent>(
        scaffoldDirective = calculatePaneScaffoldDirective(windowAdaptiveInfo)
    )
    val scope = rememberCoroutineScope()

    // QA-A5-15: la tarjeta abierta, guardada en el Bundle. El `NavHost` interno del panel de
    // detalle se recrea al cambiar el ancho (girar el teléfono pasa de 840 dp y el tablero se va a
    // dos paneles), y con él se perdía la tarjeta.
    var tarjetaAbierta by rememberSaveable { mutableStateOf<Int?>(null) }

    // QA17-06-04: y se cierra al cambiar de tablero. Con los dos paneles a la vista se cambia desde
    // la barra lateral sin pasar por el atrás —que sí lo limpiaba (QA17-03-05)—, así que el id se
    // quedaba puesto: al volver al tablero de antes se abría sola aquella tarjeta, y tocarla no hacía
    // nada porque el id ya era ese (medido en tablet). `null` al principio para no cerrar la tarjeta
    // que se restaura tras una recreación.
    var tableroPrevio by rememberSaveable { mutableStateOf<Int?>(null) }

    // Keyboard guard: panes pre-compose on phones, so a pane-level clear fires
    // while still hidden and the search field grabs focus when the user
    // navigates into the pane. Re-clear on every pane change instead.
    // Check if we're in expanded mode (tablet) where both panes are visible
    // Use WindowSizeClass directly instead of scaffoldValue to avoid state inconsistencies
    // EXPANDED breakpoint is 840dp — only truly wide windows (tablet landscape,
    // desktop) use dual pane. Tablet portrait (~800dp) stays single-pane so we
    // don't auto-jump straight to the detail. Matches the two-pane threshold of
    // the default calculatePaneScaffoldDirective.
    val isExpanded = windowAdaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)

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
            navigator.navigateTo(
                ListDetailPaneScaffoldRole.Detail,
                DetailPaneContent.Board(firstActiveBoard.id)
            )
        }
    }

    // Derive the selected board ID from the current destination
    val selectedBoardId = remember(navigator.currentDestination?.contentKey) {
        (navigator.currentDestination?.contentKey as? DetailPaneContent.Board)?.boardId
    }

    // Check if Upcoming Cards is selected
    val isUpcomingSelected = remember(navigator.currentDestination?.contentKey) {
        navigator.currentDestination?.contentKey is DetailPaneContent.UpcomingCards
    }

    NavigableListDetailPaneScaffold(
        navigator = navigator,
        defaultBackBehavior = BackNavigationBehavior.PopUntilScaffoldValueChange,
        listPane = {
            AnimatedPane {
                BoardListPaneContent(
                    boards = uiState.boards,
                    searchQuery = uiState.searchQuery,
                    isLoading = uiState.isLoading,
                    isRefreshing = uiState.isRefreshing,
                    error = uiState.error,
                    showArchived = uiState.showArchived,
                    pendingSyncCount = pendingSyncCount,
                    boardsWithPendingSync = boardsWithPendingSync,
                    pendingSyncItems = pendingSyncOperations,
                    selectedBoardId = selectedBoardId,
                    isUpcomingSelected = isUpcomingSelected,
                    isExpanded = isExpanded,
                    onSearchQueryChange = { boardsListViewModel.updateSearchQuery(it) },
                    onToggleShowArchived = { boardsListViewModel.toggleShowArchived() },
                    onBoardClick = { boardId ->
                        scope.launch {
                            navigator.navigateTo(
                                ListDetailPaneScaffoldRole.Detail,
                                DetailPaneContent.Board(boardId)
                            )
                        }
                    },
                    onBackClick = onBackClick,
                    onUpcomingCardsClick = {
                        scope.launch {
                            navigator.navigateTo(
                                ListDetailPaneScaffoldRole.Detail,
                                DetailPaneContent.UpcomingCards
                            )
                        }
                    },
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
                    onDiscardItem = { boardsListViewModel.discardPendingOperation(it) },
                    onRefresh = { boardsListViewModel.refresh() },
                    onErrorShown = { boardsListViewModel.clearError() }
                )
            }
        },
        detailPane = {
            AnimatedPane {
                when (val content = navigator.currentDestination?.contentKey) {
                    is DetailPaneContent.Board -> {
                        // El tablero seleccionado puede haber desaparecido: lo borró otro
                        // dispositivo, o su dueño te sacó del compartido. El panel se quedaba con
                        // el título del tablero muerto y un icono vacío debajo, sin decir nada
                        // (visto en el emulador el 2026-09-03). Mejor el estado de «elige un
                        // tablero», que además invita a hacer lo único que se puede hacer.
                        //
                        // `boards` vacío es «todavía cargando», no «ya no está»: sin esa guarda el
                        // panel parpadearía al vacío en cada arranque.
                        val sigueExistiendo = uiState.boards.isEmpty() ||
                            uiState.boards.any { it.id == content.boardId }

                        if (!sigueExistiendo) {
                            EmptyDetailPane()
                            return@AnimatedPane
                        }

                        // Get or create the BoardContentViewModel for this board
                        val boardContentViewModel: BoardContentViewModel = koinInject()

                        LaunchedEffect(content.boardId) {
                            if (tableroPrevio != null && tableroPrevio != content.boardId) {
                                tarjetaAbierta = null
                            }
                            tableroPrevio = content.boardId
                        }

                        BoardDetailPaneContent(
                            boardId = content.boardId,
                            boardContentViewModel = boardContentViewModel,
                            // QA-A5-15: el id vive aquí, que sobrevive a girar.
                            openCardId = tarjetaAbierta,
                            onOpenCard = { tarjetaAbierta = it },
                            onCloseCard = { tarjetaAbierta = null },
                            onBackToList = {
                                scope.launch { navigator.navigateBack() }
                            },
                            isExpanded = isExpanded,
                            onBoardDetailsClick = onBoardDetailsClick
                        )
                    }
                    is DetailPaneContent.UpcomingCards -> {
                        val upcomingCardsViewModel: UpcomingCardsViewModel = koinViewModel()

                        UpcomingCardsPaneContent(
                            viewModel = upcomingCardsViewModel,
                            onBackClick = if (isExpanded) null else {
                                { scope.launch { navigator.navigateBack() } }
                            },
                            isExpanded = isExpanded
                        )
                    }
                    null -> {
                        // Empty state when no content is selected - only show on tablets
                        if (isExpanded) {
                            EmptyDetailPane()
                        }
                    }
                }
            }
        }
    )
}

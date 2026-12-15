package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.runtime.key
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Alignment
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandVertically
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.AnimatedVisibility
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.BoardMemberAvatars
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.BoardActionToolbar
import androidx.compose.material.icons.outlined.Info
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.FilterPanel
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.BoardDisplayOptionsMenu
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardMenuActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.BoardWorkspaceContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.AddCardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.AddStackDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.EditCardTitleDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.MoveCopyCardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.RenameStackDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.DeleteStackConfirmationDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.PendingSyncSheet
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.ReorderStacksSheet
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.FocusSink
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import org.koin.compose.koinInject

/**
 * Workspace pane content for the detail pane in the adaptive layout.
 * Shows the board's stacks and cards with all workspace functionality.
 *
 * @param boardId The ID of the board to display
 * @param viewModel ViewModel for board content
 * @param onCardClick Callback when a card is clicked
 * @param onBackClick Callback when back is pressed
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardWorkspacePaneContent(
    boardId: Int,
    viewModel: BoardContentViewModel,
    onCardClick: (Int) -> Unit,
    onBackClick: (() -> Unit)? = null,
    /** Board details (labels and sharing tabs). `null` = not offered. */
    onBoardDetailsClick: (() -> Unit)? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val pendingSyncItems by viewModel.pendingSyncItems.collectAsStateWithLifecycle()
    val sessionUseCase: SessionUseCase = koinInject()
    val sessionInfo = remember { sessionUseCase.currentSessionInfo() }
    val authHeader = sessionUseCase.currentSessionInfo()?.authHeader.orEmpty()

    // Rotating used to close the dialog and lose what was typed. As in Bookmarks: the switches and
    // the **ids** are saved with `rememberSaveable`; the card or the list are resolved from the
    // state, which is not `Parcelable`.
    var showAddStackDialog by rememberSaveable { mutableStateOf(false) }
    var selectedStackId by rememberSaveable { mutableStateOf<Int?>(null) }
    var showAddCardDialog by rememberSaveable { mutableStateOf(false) }
    var showFilterPanel by rememberSaveable { mutableStateOf(false) }
    // In-board search: native M3 bar at the bottom, ALWAYS visible, filtering live, the same
    // treatment as on iOS, where a bare `.searchable` is placed at the bottom on the iPhone. The
    // query goes back to the ViewModel (`updateBoardSearchQuery`), so Android and iOS share the
    // filtering again and the board visibly narrows as you type.
    val searchFieldState = key(boardId) { rememberTextFieldState() }
    LaunchedEffect(searchFieldState) {
        snapshotFlow { searchFieldState.text.toString() }
            .collect { viewModel.updateBoardSearchQuery(it) }
    }
    // The ViewModel is shared by all boards: without this the filter carries over to the next
    // board you open.
    DisposableEffect(boardId) {
        onDispose { viewModel.clearBoardSearch() }
    }

    var editingCardId by rememberSaveable { mutableStateOf<Int?>(null) }
    var moveCopyCardId by rememberSaveable { mutableStateOf<Int?>(null) }
    var renamingStackId by rememberSaveable { mutableStateOf<Int?>(null) }
    var deletingStackId by rememberSaveable { mutableStateOf<Int?>(null) }
    // Deleting a card from the board used to call `deleteCard` straight away, without asking,
    // while the SAME action in "Upcoming cards" did confirm (`UpcomingCardsPaneContent`). The list
    // and the board also ask. It was missing here.
    var deletingCardId by rememberSaveable { mutableStateOf<Int?>(null) }
    var showPendingSyncSheet by rememberSaveable { mutableStateOf(false) }
    // The search no longer lives pinned at the bottom: the magnifier in the action bar opens it. If
    // something is typed it stays visible no matter what, or there would be no way to clear the
    // filter.
    var showSearchField by rememberSaveable { mutableStateOf(false) }
    var showReorderStacksSheet by rememberSaveable { mutableStateOf(false) }

    val stackById: (Int?) -> Stack? = { id -> id?.let { wanted -> uiState.stacks.find { it.id == wanted } } }
    val cardById: (Int?) -> Card? = { id ->
        id?.let { wanted -> uiState.stacks.firstNotNullOfOrNull { stack -> stack.cards.find { it.id == wanted } } }
    }

    // Card menu actions implementation
    val cardMenuActions = remember(boardId) {
        object : CardMenuActions {
            override fun onCardDetails(card: Card) {
                onCardClick(card.id)
            }

            override fun onEditTitle(card: Card) {
                editingCardId = card.id
            }

            override fun onAssignToMe(card: Card) {
                viewModel.assignCurrentUserToCard(card.id, card.stackId)
            }

            override fun onUnassignMyself(card: Card) {
                viewModel.unassignCurrentUserFromCard(card.id, card.stackId)
            }

            override fun onToggleMarkDone(card: Card) {
                val isDone = !card.done.isNullOrEmpty()
                viewModel.toggleCardDone(card.id, card.stackId, isDone)
            }

            override fun onMoveCopyCard(card: Card) {
                moveCopyCardId = card.id
            }

            override fun onArchiveCard(card: Card) {
                viewModel.archiveCard(card.id, card.stackId)
            }

            override fun onUnarchiveCard(card: Card) {
                viewModel.unarchiveCard(card.id, card.stackId)
            }

            override fun onDeleteCard(card: Card) {
                deletingCardId = card.id
            }
        }
    }

    // Snackbar state for error messages
    val snackbarHostState = remember { SnackbarHostState() }

    // Show error message when it changes
    LaunchedEffect(uiState.error) {
        uiState.error?.let { errorMessage ->
            // A board never downloaded and offline is not an empty board; say so and offer to retry.
            if (errorMessage == BoardContentViewModel.BOARD_NOT_DOWNLOADED) {
                val result = snackbarHostState.showSnackbar(
                    message = errorMessage,
                    actionLabel = "Retry",
                    duration = SnackbarDuration.Indefinite
                )
                if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                    viewModel.clearError()
                    viewModel.refresh()
                }
                return@let
            }
            snackbarHostState.showSnackbar(
                message = errorMessage,
                duration = SnackbarDuration.Long
            )
            // Without clearing it, the same repeated failure (e.g. "Show archived" offline, twice) left
            // `error` with the same value, the effect did not relaunch and the second failure said
            // nothing.
            viewModel.clearError()
        }
    }

    val board = uiState.board

    // From the whole board, not from what the filters let through: the ones left out could not be added.
    val allTags = remember(uiState.allStacks) {
        uiState.allStacks
            .flatMap { stack -> stack.cards }
            .flatMap { card -> card.labels ?: emptyList() }
            .distinctBy { it.id }
    }

    val allUsers = remember(uiState.allStacks) {
        uiState.allStacks
            .flatMap { stack -> stack.cards }
            .flatMap { card -> card.assignedUsers?.map { it.participant } ?: emptyList() }
            .distinctBy { it.uid }
    }

    val backdropBlur = rememberBackdropBlurState()

    // The board is the DETAIL pane of a list-detail scaffold, so what matters is the pane width and
    // not the window width: on a tablet with the list beside it the pane can be narrow even if
    // the screen is huge. Above 840dp the actions fit at the top and the floating bar is not
    // needed.
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val widePane = maxWidth >= 840.dp
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    snackbar = { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                )
            },
            topBar = {
                BackdropBlurTopBar(state = backdropBlur) {
                // The progress bar is OVERLAID in a Box, not stacked in a Column: that way appearing and
                // disappearing does not change the top bar height and the board does not jump 4dp on every
                // refresh.
                Column {
                Box {
                TopAppBar(
                    title = {
                        Text(
                            text = board?.title ?: "Board",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    },
                    navigationIcon = {
                        if (onBackClick != null) {
                            FilledIconButton(
                                onClick = onBackClick,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = "Back"
                                )
                            }
                        }
                    },
                    actions = {
                        // From the canvas design: who is on the board, without opening the details.
                        BoardMemberAvatars(
                            names = board?.users.orEmpty().map { it.displayname?.takeIf(String::isNotBlank) ?: it.uid },
                            uids = board?.users.orEmpty().map { it.uid },
                            modifier = Modifier.padding(end = 4.dp)
                        )

                        // Pending sync button (conditional). With both panes visible (no "back") the board list
                        // already draws it, with the pending count of the whole account: a second one would show
                        // here.
                        if (pendingSyncCount > 0 && onBackClick != null) {
                            BadgedBox(
                                badge = {
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    ) {
                                        Text(text = pendingSyncCount.toString())
                                    }
                                }
                            ) {
                                FilledIconButton(
                                    onClick = { showPendingSyncSheet = true },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CloudSync,
                                        contentDescription = "Sync pending changes"
                                    )
                                }
                            }
                        }

                        // Add stack button (first action for easy access).
                        // Creating a column needs `manage`, `edit` is not enough: on a shared board without that
                        // permission the server returns 403, so the button is hidden instead of offering something
                        // that will fail.
                        if (widePane && board?.permissions?.manage == true) {
                            FilledIconButton(
                                onClick = { showAddStackDialog = true },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = "Add stack"
                                )
                            }
                        }

                        // Filter icon with badge (reactive via uiState)
                        val activeFiltersCount = uiState.activeFiltersCount
                        if (widePane) {
                        if (onBoardDetailsClick != null) {
                            FilledIconButton(
                                onClick = onBoardDetailsClick,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = "Board details"
                                )
                            }
                        }
                        BadgedBox(
                            badge = {
                                if (activeFiltersCount > 0) {
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ) {
                                        Text(text = activeFiltersCount.toString())
                                    }
                                }
                            }
                        ) {
                            FilledIconButton(
                                onClick = { showFilterPanel = true },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FilterList,
                                    contentDescription = "Filters"
                                )
                            }
                        }

                        // View options menu (last)
                        BoardDisplayOptionsMenu(
                            showArchivedCards = uiState.showArchivedCards,
                            isCompactMode = uiState.isCompactMode,
                            showCardCoverImages = uiState.showCardCoverImages,
                            onToggleArchivedCards = { viewModel.toggleShowArchivedCards() },
                            onToggleCompactMode = { viewModel.toggleCompactMode() },
                            onToggleCardCoverImages = { viewModel.toggleShowCardCoverImages() },
                            onReorderStacks = if (board?.permissions?.manage == true) {
                                { showReorderStacksSheet = true }
                            } else null,
                            onRefresh = { viewModel.refresh() }
                        )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
                    )
                )
                if (isRefreshing) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(androidx.compose.ui.Alignment.BottomCenter)
                    )
                }
                }

                // Material defines the search bar as "a persistent and prominent field AT THE TOP", and for
                // large screens it calls for `DockedSearchBar` instead of `SearchBar`: the full-screen
                // expansion makes no sense in a wide pane. This also makes the board pane read like the list
                // pane, which already had its search at the top (there used to be two search fields on the
                // same screen, one top left and another bottom right).
                //
                // On mobile it stays at the bottom on purpose: thumb reach rules there, and it is what iOS
                // does with `.searchable` on the iPhone.
                if (widePane) {
                    BoardDockedSearch(
                        state = searchFieldState,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                    )
                }

                }
                }
            },
            bottomBar = {
                // The `safeDrawing` below covers the gesture bar and the keyboard at once; adding
                // `navigationBarsPadding()` + `imePadding()` sums them and with the keyboard open the bar
                // floats.
                Column(
                    modifier = Modifier.windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
                    )
                ) {
                    // With text typed the search stays visible no matter what: otherwise there would be no way
                    // to clear the filter.
                    val searchOpen = showSearchField || searchFieldState.text.isNotEmpty()
                    // In a wide pane the search does NOT go down here: it goes up to the top bar as a
                    // `DockedSearchBar` (see above). Down here it stays only on mobile.
                    AnimatedVisibility(
                        visible = !widePane && searchOpen,
                        // It enters growing from the bottom and leaves the way it came, so it reads as coming out of
                        // the action bar itself and not as a bar appearing out of nowhere on top.
                        enter = expandVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            expandFrom = Alignment.Bottom
                        ) + fadeIn(),
                        exit = shrinkVertically(
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            shrinkTowards = Alignment.Bottom
                        ) + fadeOut(),
                    ) {
                        BoardSearchInputBar(
                            state = searchFieldState,
                            onClose = { showSearchField = false }
                        )
                    }
                    if (!widePane) {
                        BoardActionToolbar(
                            onSearchClick = { showSearchField = true },
                            onFilterClick = { showFilterPanel = true },
                            activeFiltersCount = uiState.activeFiltersCount,
                            onAddClick = if (board?.permissions?.manage == true) {
                                { showAddStackDialog = true }
                            } else null,
                            onDetailsClick = onBoardDetailsClick,
                            overflow = {
                                BoardDisplayOptionsMenu(
                                    showArchivedCards = uiState.showArchivedCards,
                                    isCompactMode = uiState.isCompactMode,
                                    showCardCoverImages = uiState.showCardCoverImages,
                                    onToggleArchivedCards = { viewModel.toggleShowArchivedCards() },
                                    onToggleCompactMode = { viewModel.toggleCompactMode() },
                                    onToggleCardCoverImages = { viewModel.toggleShowCardCoverImages() },
                                    onReorderStacks = if (board?.permissions?.manage == true) {
                                { showReorderStacksSheet = true }
                            } else null,
                                    onRefresh = { viewModel.refresh() },
                                    plain = true
                                )
                            }
                        )
                    }
                }
            }
        ) { paddingValues ->
            val topInset = paddingValues.calculateTopPadding()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // No top padding here on purpose: the inset is applied
                    // INSIDE `BoardWorkspaceContent` (via its `topPadding`
                    // param) so the Haze source still extends behind the
                    // top bar to give it real content to blur.
                    .padding(top = if (backdropBlur.isSupported) 0.dp else topInset)
                    // No bottom margin ON PURPOSE: the action bar FLOATS and the cards have to pass under it. The
                    // room for the last card to scroll above it goes as the `contentPadding` of each column
                    // (`bottomPadding`), not as a container margin.
                    .backdropBlurSource(backdropBlur)
            ) {
                BoardWorkspaceContent(
                    board = board,
                    topPadding = if (backdropBlur.isSupported) topInset else 0.dp,
                    bottomPadding = paddingValues.calculateBottomPadding(),
                    stacks = uiState.stacks,
                    authHeader = authHeader,
                    serverUrl = sessionInfo?.baseUrl.orEmpty(),
                    currentUserId = sessionInfo?.username.orEmpty(),
                    isLoading = uiState.isLoading,
                    initialLoadComplete = uiState.initialLoadComplete,
                    isCompactMode = uiState.isCompactMode,
                    showCardCoverImages = uiState.showCardCoverImages,
                    stacksReady = uiState.stacksReady,
                    searchQuery = uiState.boardSearchQuery,
                    useHorizontalScroll = true, // Tablet: horizontal scroll with multiple columns
                    columnWidth = 320, // Column width for tablet
                    onCardClick = { card ->
                        onCardClick(card.id)
                    },
                    onAddCard = { stack ->
                        selectedStackId = stack.id
                        showAddCardDialog = true
                    },
                    onAddStack = {
                        showAddStackDialog = true
                    },
                    onCardMoved = { card, fromStackId, toStackId, newIndex ->
                        viewModel.moveCard(card, fromStackId, toStackId, newIndex)
                    },
                    onStacksReordered = { reorderedStacks ->
                        viewModel.reorderStacks(reorderedStacks)
                    },
                    onRenameStack = { stack ->
                        renamingStackId = stack.id
                    },
                    onArchiveAllCards = { stack ->
                        viewModel.archiveAllCardsInStack(stack.id)
                    },
                    onDeleteStack = { stack ->
                        deletingStackId = stack.id
                    },
                    cardMenuActions = cardMenuActions,
                    onLoadStackImages = { stackId ->
                        viewModel.loadImagesForStack(stackId)
                    }
                )

                // With an always-present text field, the pane gives it the initial focus and the keyboard
                // pops up on entering the board. This 1 dp sink takes the focus first.
                FocusSink()

                // Filter panel bottom sheet
                FilterPanel(
                    isVisible = showFilterPanel,
                    availableTags = allTags,
                    availableUsers = allUsers,
                    selectedTags = uiState.filterByTags,
                    selectedUsers = uiState.filterByUsers,
                    statusFilter = uiState.filterByStatus,
                    dueDateFilter = uiState.filterByDueDate,
                    onToggleTag = { viewModel.toggleTagFilter(it) },
                    onToggleUser = { viewModel.toggleUserFilter(it) },
                    onStatusFilterChange = { viewModel.setStatusFilter(it) },
                    onDueDateFilterChange = { viewModel.setDueDateFilter(it) },
                    onClearFilters = {
                        viewModel.clearAllFilters()
                        searchFieldState.clearText()
                    },
                    onDismiss = { showFilterPanel = false }
                )

                // Pending sync sheet
                if (showPendingSyncSheet) {
                    PendingSyncSheet(
                        isVisible = showPendingSyncSheet,
                        pendingItems = pendingSyncItems,
                        onDismiss = { showPendingSyncSheet = false },
                        onSyncAll = {
                            viewModel.syncAll()
                            showPendingSyncSheet = false
                        },
                        onDiscardItem = { viewModel.discardPendingOperation(it) }
                    )
                }
            }
        }
    }

    // Sheets
    ReorderStacksSheet(
        isVisible = showReorderStacksSheet,
        // The whole board, not just what the search lets you see.
        stacks = uiState.allStacks,
        onDismiss = { showReorderStacksSheet = false },
        onReorderStacks = { reorderedStacks ->
            viewModel.reorderStacks(reorderedStacks)
        }
    )

    // Dialogs
    if (showAddStackDialog && board != null) {
        AddStackDialog(
            onDismiss = { showAddStackDialog = false },
            onAdd = { title ->
                viewModel.createStack(title)
                showAddStackDialog = false
            }
        )
    }

    stackById(selectedStackId)?.takeIf { showAddCardDialog }?.let { stack ->
        AddCardDialog(
            stackTitle = stack.title,
            onDismiss = {
                showAddCardDialog = false
                selectedStackId = null
            },
            onAdd = { title, description ->
                viewModel.createCard(stack.id, title, description)
                showAddCardDialog = false
                selectedStackId = null
            }
        )
    }

    cardById(editingCardId)?.let { card ->
        EditCardTitleDialog(
            currentTitle = card.title,
            onDismiss = {
                editingCardId = null
            },
            onConfirm = { newTitle ->
                viewModel.updateCardTitle(card, newTitle)
                editingCardId = null
            }
        )
    }

    // Move/Copy card dialog
    cardById(moveCopyCardId)?.let { card ->
        val availableBoards by viewModel.getAvailableBoards()
            .collectAsStateWithLifecycle(initialValue = emptyList())

        MoveCopyCardDialog(
            currentBoardId = boardId,
            availableBoards = availableBoards,
            onDismiss = {
                moveCopyCardId = null
            },
            onMoveCard = { targetBoardId, targetStackId ->
                viewModel.moveCardToBoard(
                    card = card,
                    sourceStackId = card.stackId,
                    targetBoardId = targetBoardId,
                    targetStackId = targetStackId
                )
                moveCopyCardId = null
            },
            onCopyCard = { targetBoardId, targetStackId ->
                viewModel.copyCardToBoard(
                    card = card,
                    targetBoardId = targetBoardId,
                    targetStackId = targetStackId
                )
                moveCopyCardId = null
            },
            onLoadBoardStacks = { selectedBoardId ->
                viewModel.getStacksForBoard(selectedBoardId)
            }
        )
    }

    // Rename stack dialog
    stackById(renamingStackId)?.let { stack ->
        RenameStackDialog(
            currentTitle = stack.title,
            onDismiss = {
                renamingStackId = null
            },
            onConfirm = { newTitle ->
                viewModel.renameStack(stack.id, newTitle)
                renamingStackId = null
            }
        )
    }

    // Delete stack confirmation dialog
    stackById(deletingStackId)?.let { stack ->
        DeleteStackConfirmationDialog(
            stackTitle = stack.title,
            onDismiss = {
                deletingStackId = null
            },
            onConfirm = {
                viewModel.deleteStack(stack.id)
                deletingStackId = null
            }
        )
    }

    // Delete card confirmation dialog, same text as in "Upcoming cards".
    cardById(deletingCardId)?.let { card ->
        AlertDialog(
            onDismissRequest = { deletingCardId = null },
            title = { Text("Delete card") },
            text = { Text("Delete \"${card.title}\"? This can't be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteCard(card.id, card.stackId)
                        deletingCardId = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingCardId = null }) { Text("Cancel") }
            }
        )
    }
}
}

/**
 * The board search bar: attached at the bottom and always visible, like the native iOS
 * `.searchable` on the iPhone.
 *
 * It uses the Material 3 search field (`SearchBarDefaults.InputField`) and not the whole
 * `SearchBar` on purpose: `SearchBar` expands into a suggestions surface that would cover exactly
 * what we want to see here, the board narrowing as you type. That is why `expanded = false` and
 * `onExpandedChange` is empty: it stays in its pill shape and only collects text.
 *
 * At the bottom and not at the top because that is where the thumb reaches, and because the board
 * scrolls horizontally: a bar tied to the vertical scroll would be of no use here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BoardDockedSearch(
    state: TextFieldState,
    modifier: Modifier = Modifier
) {
    // `expanded` fixed to false and empty content: the search filters the board LIVE, it does not
    // open a list of suggestions. What we want from the component is its docked shape and its
    // contained width, not the results panel.
    DockedSearchBar(
        inputField = {
            SearchBarDefaults.InputField(
                state = state,
                onSearch = {},
                expanded = false,
                onExpandedChange = {},
                placeholder = { Text("Search cards and lists") },
                leadingIcon = {
                    Icon(imageVector = Icons.Outlined.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (state.text.isNotEmpty()) {
                        IconButton(
                            onClick = { state.clearText() },
                            modifier = Modifier.testTag("board_search_close")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear search"
                            )
                        }
                    }
                }
            )
        },
        expanded = false,
        onExpandedChange = {},
        modifier = modifier,
        content = {}
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BoardSearchInputBar(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    /**
     * What to do with the X besides clearing the field. On mobile it closes the search; in a wide
     * pane it is `null`, because the search is always shown there and there is nothing to close.
     */
    onClose: (() -> Unit)? = null
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        // The M3 `InputField` comes with a TRANSPARENT container because, inside a `SearchBar`, the
        // surface is supplied by the parent. On its own it looked flat against the background, so it
        // gets the same wrapper the `SearchBar` would give it: its shape and container color, neither
        // invented nor eyeballed.
        Surface(
            shape = SearchBarDefaults.inputFieldShape,
            color = SearchBarDefaults.colors().containerColor,
            tonalElevation = SearchBarDefaults.TonalElevation,
            shadowElevation = SearchBarDefaults.ShadowElevation,
            modifier = Modifier.fillMaxWidth()
        ) {
        SearchBarDefaults.InputField(
            state = state,
            onSearch = {},
            expanded = false,
            onExpandedChange = {},
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search cards and lists") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null
                )
            },
            trailingIcon = {
                if (state.text.isNotEmpty() || onClose != null) {
                    IconButton(
                        onClick = {
                            state.clearText()
                            onClose?.invoke()
                        },
                        modifier = Modifier.testTag("board_search_close")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = if (onClose != null) "Close search" else "Clear search"
                        )
                    }
                }
            }
        )
        }
    }
}

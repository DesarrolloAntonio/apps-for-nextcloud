package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.BoardActionToolbar
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.BoardDisplayOptionsMenu
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.BoardViewActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.NoBoardViewActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardMenuActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.NoCardMenuActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.BoardWorkspaceContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.BoardUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.FocusSink
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack

/** What can be done on an open board. */
data class BoardActions(
    /** Opening a card is the first entry of its menu. */
    val cards: CardMenuActions,
    val lists: StackActions,
    val view: BoardViewActions,
    val onOpenFilters: () -> Unit,
    /** The changes that have not been uploaded. */
    val onOpenPending: () -> Unit
)

/** What can be done with the lists of a board. */
data class StackActions(
    val onAdd: () -> Unit,
    val onAddCard: (Stack) -> Unit,
    val onRename: (Stack) -> Unit,
    val onArchiveCards: (Stack) -> Unit,
    val onDelete: (Stack) -> Unit,
    /** All the ones on screen, in their new order. */
    val onReorder: (List<Stack>) -> Unit,
    val onMoveCard: (card: Card, fromStackId: Int, toStackId: Int, newIndex: Int) -> Unit,
    /** It has come into view, and the images of its cards are needed. */
    val onShown: (stackId: Int) -> Unit
)

/** Above it the actions fit at the top, and the floating bar is not needed. */
private val WidePane = 840.dp

/**
 * An open board: its lists and its cards.
 *
 * @param searchField what is typed in it narrows the board live.
 * @param onBackClick null with the list of boards in view.
 * @param onBoardDetailsClick its labels and who it is shared with.
 */
@Composable
fun BoardWorkspacePaneContent(
    state: BoardUiState,
    actions: BoardActions,
    searchField: TextFieldState,
    isRefreshing: Boolean,
    pendingCount: Int,
    snackbar: SnackbarHostState,
    onBackClick: (() -> Unit)?,
    onBoardDetailsClick: () -> Unit
) {
    val blur = rememberBackdropBlurState()

    // The board is the DETAIL pane of a list-detail scaffold, so what matters is the pane width and
    // not the window width: on a tablet with the list beside it the pane can be narrow even if
    // the screen is huge.
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= WidePane
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { ErrorSnackbar(snackbar) },
            topBar = {
                BoardTopBar(
                    state = state,
                    actions = actions,
                    isWide = isWide,
                    searchField = searchField,
                    isRefreshing = isRefreshing,
                    pendingCount = pendingCount,
                    blur = blur,
                    onBackClick = onBackClick,
                    onBoardDetailsClick = onBoardDetailsClick
                )
            },
            bottomBar = {
                // The `safeDrawing` covers the gesture bar and the keyboard at once; adding `navigationBarsPadding()` +
                // `imePadding()` sums them and with the keyboard open the bar floats.
                Column(
                    modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                ) {
                    // In a wide pane all of it is in the top bar. The room of the keyboard is still needed.
                    if (!isWide) BoardBottomBar(state, actions, searchField, onBoardDetailsClick)
                }
            }
        ) { insets ->
            val top = insets.calculateTopPadding()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // No top padding here on purpose: the inset is applied INSIDE `BoardWorkspaceContent` so the Haze
                    // source still extends behind the top bar to give it real content to blur.
                    //
                    // No bottom margin either: the action bar FLOATS and the cards have to pass under it.
                    .padding(top = if (blur.isSupported) 0.dp else top)
                    .backdropBlurSource(blur)
            ) {
                BoardWorkspaceContent(
                    state = state,
                    actions = actions,
                    topPadding = if (blur.isSupported) top else 0.dp,
                    bottomPadding = insets.calculateBottomPadding()
                )
                // In a wide pane the search field is always present: the pane would give it the initial focus and the
                // keyboard would pop up on entering the board. This 1 dp sink takes the focus first.
                FocusSink()
            }
        }
    }
}

@Composable
private fun ErrorSnackbar(state: SnackbarHostState) {
    SnackbarHost(state) { data ->
        Snackbar(
            snackbarData = data,
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
    }
}

/** The floating bar with the actions of the board and, over it, the search when it is open. */
@Composable
private fun BoardBottomBar(
    state: BoardUiState,
    actions: BoardActions,
    searchField: TextFieldState,
    onBoardDetailsClick: () -> Unit
) {
    var isSearchOpen by rememberSaveable { mutableStateOf(false) }

    BoardSearchInputBar(
        state = searchField,
        // With something typed it stays visible no matter what: otherwise there would be no way to clear the filter.
        isVisible = isSearchOpen || searchField.text.isNotEmpty(),
        onClose = { isSearchOpen = false }
    )
    BoardActionToolbar(
        onSearchClick = { isSearchOpen = true },
        onFilterClick = actions.onOpenFilters,
        activeFiltersCount = state.activeFiltersCount,
        onAddClick = actions.lists.onAdd.takeIf { state.board?.permissions?.manage == true },
        onDetailsClick = onBoardDetailsClick,
        overflow = { BoardDisplayOptionsMenu(state, actions.view, isPlain = true) }
    )
}

/** For the previews of the board and of its pieces. */
internal val NoBoardActions = BoardActions(
    cards = NoCardMenuActions,
    lists = StackActions(
        onAdd = {},
        onAddCard = {},
        onRename = {},
        onArchiveCards = {},
        onDelete = {},
        onReorder = {},
        onMoveCard = { _, _, _, _ -> },
        onShown = {}
    ),
    view = NoBoardViewActions,
    onOpenFilters = {},
    onOpenPending = {}
)

private val filled = BoardUiState(
    board = DeckPreviewData.sampleBoard,
    stacks = DeckPreviewData.stacks,
    allStacks = DeckPreviewData.stacks,
    isLoading = false,
    initialLoadComplete = true,
    stacksReady = true
)

@Composable
private fun PanePreview(state: BoardUiState, isRefreshing: Boolean = false, search: String = "") {
    AppTheme {
        BoardWorkspacePaneContent(
            state = state,
            actions = NoBoardActions,
            searchField = rememberTextFieldState(search),
            isRefreshing = isRefreshing,
            pendingCount = 2,
            snackbar = remember { SnackbarHostState() },
            onBackClick = {},
            onBoardDetailsClick = {}
        )
    }
}

@ThemePreviews
@Composable
private fun BoardFilledPreview() = PanePreview(filled.copy(activeFiltersCount = 1))

@Preview(name = "Tablet", device = "spec:width=1280dp,height=800dp")
@Composable
private fun BoardOnTabletPreview() = PanePreview(filled, isRefreshing = true)

@ThemePreviews
@Composable
private fun BoardCompactPreview() = PanePreview(filled.copy(isCompactMode = true))

@ThemePreviews
@Composable
private fun BoardWithoutMatchesPreview() =
    PanePreview(filled.copy(stacks = emptyList(), boardSearchQuery = "invoice"), search = "invoice")

@ThemePreviews
@Composable
private fun BoardEmptyPreview() = PanePreview(filled.copy(stacks = emptyList(), allStacks = emptyList()))

@ThemePreviews
@Composable
private fun BoardNotFoundPreview() = PanePreview(BoardUiState(isLoading = false, initialLoadComplete = true))

@ThemePreviews
@Composable
private fun BoardLoadingPreview() = PanePreview(BoardUiState(board = DeckPreviewData.sampleBoard))

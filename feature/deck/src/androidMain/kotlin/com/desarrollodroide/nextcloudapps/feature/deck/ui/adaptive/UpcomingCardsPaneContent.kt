package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Surface
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.UpcomingCardsContent
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardMenuActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.EditCardTitleDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.MoveCopyCardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.UpcomingCardsViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * Content for the Upcoming Cards in the detail pane of the adaptive layout.
 * Displays categorized cards with due dates in a collapsible list format.
 * Contains internal navigation to CardDetails.
 *
 * @param viewModel ViewModel for upcoming cards
 * @param onBackClick Callback when navigating back (only shown on phones)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpcomingCardsPaneContent(
    viewModel: UpcomingCardsViewModel,
    onBackClick: (() -> Unit)?
) {
    val detailNavController = rememberNavController()

    NavHost(
        navController = detailNavController,
        startDestination = "upcoming"
    ) {
        composable("upcoming") {
            UpcomingCardsListContent(
                viewModel = viewModel,
                onBackClick = onBackClick,
                onCardClick = { boardId, cardId ->
                    detailNavController.navigate("card/$boardId/$cardId")
                }
            )
        }

        composable(
            route = "card/{boardId}/{cardId}",
            arguments = listOf(
                navArgument("boardId") { type = NavType.IntType },
                navArgument("cardId") { type = NavType.IntType }
            )
        ) { backStackEntry ->
            val boardId = backStackEntry.arguments?.getInt("boardId") ?: 0
            val cardId = backStackEntry.arguments?.getInt("cardId") ?: 0

            // Get a BoardContentViewModel to load the board and card details
            val boardContentViewModel: BoardContentViewModel = koinInject()

            // Load the board data when navigating to card details
            LaunchedEffect(boardId) {
                boardContentViewModel.loadBoard(boardId)
            }

            CardDetailsPaneContent(
                openedCardId = cardId,
                viewModel = boardContentViewModel,
                onBackClick = { detailNavController.popBackStack() }
            )
        }
    }
}

/**
 * Internal content showing the list of upcoming cards.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UpcomingCardsListContent(
    viewModel: UpcomingCardsViewModel,
    onBackClick: (() -> Unit)?,
    onCardClick: (boardId: Int, cardId: Int) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val sessionUseCase: SessionUseCase = koinInject()
    val sessionInfo = remember { sessionUseCase.currentSessionInfo() }
    val authHeader = sessionUseCase.currentSessionInfo()?.authHeader.orEmpty()
    val coroutineScope = rememberCoroutineScope()

    val backdropBlur = rememberBackdropBlurState()

    LaunchedEffect(Unit) { viewModel.refresh() }

    // Card overflow menu, as on the web.
    //
    // ALL the entries that `CardOptionsMenu` draws have to be implemented, because it always shows them: one left
    // unwired would do nothing when tapped.
    var editingCard by remember { mutableStateOf<Card?>(null) }
    var moveCopyCard by remember { mutableStateOf<Card?>(null) }
    var deletingCard by remember { mutableStateOf<Card?>(null) }

    val cardMenuActions = remember(viewModel) {
        object : CardMenuActions {
            override fun onCardDetails(card: Card) {
                // Same as tapping the card: its board has to be resolved first.
                coroutineScope.launch {
                    viewModel.findBoardIdOfStack(card.stackId)?.let { boardId -> onCardClick(boardId, card.id) }
                }
            }

            override fun onEditTitle(card: Card) { editingCard = card }
            override fun onAssignToMe(card: Card) = viewModel.assignToMe(card)
            override fun onUnassignMyself(card: Card) = viewModel.unassignMyself(card)
            override fun onToggleMarkDone(card: Card) = viewModel.toggleMarkDone(card)
            override fun onMoveCopyCard(card: Card) { moveCopyCard = card }
            override fun onArchiveCard(card: Card) = viewModel.archiveCard(card)

            // Archived cards never get here: `GetUpcomingCardsUseCase` filters them out, so unarchiving
            // makes no sense on this screen and `CardOptionsMenu` does not show it (`isCardArchived` is
            // false).
            override fun onUnarchiveCard(card: Card) = Unit

            override fun onDeleteCard(card: Card) { deletingCard = card }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        val snackbarHostState = remember { SnackbarHostState() }
        val resources = LocalResources.current
        LaunchedEffect(uiState.actionError) {
            uiState.actionError?.let { message ->
                snackbarHostState.showSnackbar(message.asString(resources))
                viewModel.clearActionError()
            }
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                BackdropBlurTopBar(state = backdropBlur) {
                    TopAppBar(
                        title = {
                            Text(
                                text = stringResource(R.string.deck_upcoming_cards),
                                fontWeight = FontWeight.Bold,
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
                                        contentDescription = stringResource(UiR.string.common_back)
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent,
                            scrolledContainerColor = Color.Transparent
                        )
                    )
                }
            }
        ) { paddingValues ->
            val topInset = paddingValues.calculateTopPadding()
            PullToRefreshBox(
                // The progress bar below says that the boards are arriving: this is only the gesture.
                isRefreshing = false,
                onRefresh = viewModel::refresh,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = if (backdropBlur.isSupported) 0.dp else topInset)
                    .backdropBlurSource(backdropBlur)
            ) {
                UpcomingCardsContent(
                    uiState = uiState,
                    authHeader = authHeader,
                    serverUrl = sessionInfo?.baseUrl.orEmpty(),
                    topPadding = if (backdropBlur.isSupported) topInset else 0.dp,
                    onCardClick = { card ->
                        coroutineScope.launch {
                            viewModel.findBoardIdOfStack(card.stackId)
                                ?.let { boardId -> onCardClick(boardId, card.id) }
                        }
                    },
                    onToggleSection = { category ->
                        viewModel.toggleSection(category)
                    },
                    cardMenuActions = cardMenuActions,
                    currentUserId = sessionInfo?.username.orEmpty()
                )
                // The boards are downloaded one at a time, and the list grows meanwhile.
                if (uiState.isFetchingBoards && !uiState.isLoading) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(top = if (backdropBlur.isSupported) topInset else 0.dp)
                    )
                }
            }
        }
    }

    // ---------- Menu dialogs ----------

    editingCard?.let { card ->
        EditCardTitleDialog(
            currentTitle = card.title,
            onDismiss = { editingCard = null },
            onConfirm = { newTitle ->
                viewModel.updateCardTitle(card, newTitle)
                editingCard = null
            }
        )
    }

    moveCopyCard?.let { card ->
        val availableBoards by viewModel.getAvailableBoards()
            .collectAsStateWithLifecycle(initialValue = emptyList())
        // The source board does not come with the card: it is resolved from its stack, like the
        // ViewModel actions do.
        var sourceBoardId by remember(card.id) { mutableStateOf<Int?>(null) }
        LaunchedEffect(card.id) {
            sourceBoardId = viewModel.findBoardIdOfStack(card.stackId)
        }

        MoveCopyCardDialog(
            currentBoardId = sourceBoardId ?: 0,
            availableBoards = availableBoards,
            onDismiss = { moveCopyCard = null },
            onMoveCard = { targetBoardId, targetStackId ->
                viewModel.moveCardToBoard(card, targetBoardId, targetStackId)
                moveCopyCard = null
            },
            onCopyCard = { targetBoardId, targetStackId ->
                viewModel.copyCardToBoard(card, targetBoardId, targetStackId)
                moveCopyCard = null
            },
            onLoadBoardStacks = { selectedBoardId -> viewModel.getStacksForBoard(selectedBoardId) }
        )
    }

    deletingCard?.let { card ->
        AlertDialog(
            onDismissRequest = { deletingCard = null },
            title = { Text(stringResource(R.string.deck_delete_card)) },
            text = { Text(stringResource(R.string.deck_delete_this_cant_be_undone, card.title)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteCard(card)
                    deletingCard = null
                }) {
                    Text(stringResource(UiR.string.common_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingCard = null }) { Text(stringResource(UiR.string.common_cancel)) }
            }
        )
    }
}

package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.UpcomingCardsContent
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardMenuActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.EditCardTitleDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.MoveCopyCardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.UpcomingCardsViewModel
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * Content for the Upcoming Cards in the detail pane of the adaptive layout.
 * Displays categorized cards with due dates in a collapsible list format.
 * Contains internal navigation to CardDetails.
 *
 * @param viewModel ViewModel for upcoming cards
 * @param onBackClick Callback when navigating back (only shown on phones)
 * @param isExpanded Whether the layout is in expanded mode (tablet with both panes visible)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpcomingCardsPaneContent(
    viewModel: UpcomingCardsViewModel,
    onBackClick: (() -> Unit)?,
    isExpanded: Boolean = false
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
                cardId = cardId,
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

    // ABS-05c — menú ⋮ de tarjeta, como en la web (`/index.php/apps/deck/upcoming`).
    //
    // Se implementan TODAS las entradas que pinta `CardOptionsMenu`, no algunas: ese menú las
    // muestra siempre, así que dejar un hueco sin cablear volvería a producir entradas muertas,
    // que es justo lo que arregla ABS-05.
    var editingCard by remember { mutableStateOf<Card?>(null) }
    var moveCopyCard by remember { mutableStateOf<Card?>(null) }
    var deletingCard by remember { mutableStateOf<Card?>(null) }

    val cardMenuActions = remember(viewModel) {
        object : CardMenuActions {
            override fun onCardDetails(card: Card) {
                // Lo mismo que tocar la tarjeta: hay que resolver antes su tablero.
                coroutineScope.launch {
                    onCardClick(viewModel.getBoardIdForStack(card.stackId), card.id)
                }
            }

            override fun onEditTitle(card: Card) { editingCard = card }
            override fun onAssignToMe(card: Card) = viewModel.assignToMe(card)
            override fun onUnassignMyself(card: Card) = viewModel.unassignMyself(card)
            override fun onToggleMarkDone(card: Card) = viewModel.toggleMarkDone(card)
            override fun onMoveCopyCard(card: Card) { moveCopyCard = card }
            override fun onArchiveCard(card: Card) = viewModel.archiveCard(card)

            // Aquí no llegan tarjetas archivadas: `GetUpcomingCardsUseCase` las filtra, así que
            // desarchivar no tiene sentido en esta pantalla y `CardOptionsMenu` no lo enseña
            // (`isCardArchived` va a false).
            override fun onUnarchiveCard(card: Card) = Unit

            override fun onDeleteCard(card: Card) { deletingCard = card }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        // QA-A5-05: lo que se hace desde el ⋮ de aquí fallaba en silencio (sólo al log).
        val snackbarHostState = remember { SnackbarHostState() }
        LaunchedEffect(uiState.actionError) {
            uiState.actionError?.let { aviso ->
                snackbarHostState.showSnackbar(aviso)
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
                                text = "Upcoming cards",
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
                                        contentDescription = "Back"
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
            Box(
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
                            val boardId = viewModel.getBoardIdForStack(card.stackId)
                            onCardClick(boardId, card.id)
                        }
                    },
                    onToggleSection = { category ->
                        viewModel.toggleSection(category)
                    },
                    cardMenuActions = cardMenuActions,
                    currentUserId = sessionInfo?.username.orEmpty()
                )
                // F19 (QA 2026-11-13): los tableros llegan de uno en uno y la lista crecía (4 → 32)
                // sin señal de que faltaban. Una barra fina arriba mientras tanto.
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

    // ---------- Diálogos del menú (ABS-05c) ----------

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
        // El tablero de origen no viene en la tarjeta: se resuelve desde su pila, igual que hacen
        // las acciones del ViewModel.
        var sourceBoardId by remember(card.id) { mutableStateOf<Int?>(null) }
        LaunchedEffect(card.id) {
            sourceBoardId = runCatching { viewModel.getBoardIdForStack(card.stackId) }.getOrNull()
        }

        MoveCopyCardDialog(
            card = card,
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
            title = { Text("Delete card") },
            text = { Text("Delete \"${card.title}\"? This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteCard(card)
                    deletingCard = null
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingCard = null }) { Text("Cancel") }
            }
        )
    }
}

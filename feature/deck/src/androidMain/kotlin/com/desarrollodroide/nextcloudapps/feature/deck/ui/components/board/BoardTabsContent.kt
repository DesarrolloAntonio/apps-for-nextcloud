package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board

import com.desarrollodroide.nextcloudapps.model.deck.cardBoardOrder
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardItem
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardMenuActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.stack.EmptyListsContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.stack.NoSearchResultsContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.stack.StackColumnCard
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.reorderable.KanbanReorderContainer
import com.desarrollodroide.reorderable.rememberKanbanReorderState

/**
 * Displays board content with horizontal scrolling stack columns.
 * Uses LazyRow for both phone and tablet with different column widths.
 * - Phone: Column width = screen width - padding (one column visible at a time)
 * - Tablet: Column width = 300dp (multiple columns visible)
 *
 * Uses compose-reorderable (KanOne pattern) for drag & drop:
 * - ONE gesture handler on the entire board container
 * - Card drag: within-column reorder + cross-column transfer
 * - Column drag: long press on header to reorder stacks
 * - Auto-scroll: vertical (within column) + horizontal (board)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardTabsContent(
    board: Board,
    stacks: List<Stack>,
    authHeader: String,
    serverUrl: String,
    currentUserId: String? = null,
    isCompactMode: Boolean,
    showCardCoverImages: Boolean = true,
    isDragDropEnabled: Boolean = true,
    stacksReady: Boolean = true,
    useHorizontalScroll: Boolean = true,
    columnWidth: Int = 300,
    onCardClick: (Card) -> Unit,
    onAddCard: (Stack) -> Unit,
    onAddStack: () -> Unit,
    onCardMoved: ((card: Card, fromStackId: Int, toStackId: Int, newIndex: Int) -> Unit)? = null,
    onStacksReordered: ((List<Stack>) -> Unit)? = null,
    onRenameStack: (Stack) -> Unit,
    onArchiveAllCards: (Stack) -> Unit,
    onDeleteStack: (Stack) -> Unit,
    cardMenuActions: CardMenuActions? = null,
    onLoadStackImages: ((stackId: Int) -> Unit)? = null,
    /** Lo que hay escrito en el buscador del tablero, para no confundir «sin resultados» con «sin columnas». */
    searchQuery: String = "",
    /** Hueco al final de cada columna, para que la barra flotante no tape la última tarjeta. */
    bottomPadding: Dp = 0.dp
) {
    val boardColor = remember(board.color) { ColorUtils.parseColorString(board.color) }
    // Crear/renombrar/borrar columnas es estructura del tablero: pide `manage`, no basta `edit`.
    // En un tablero compartido donde sólo tienes `edit` el servidor las rechaza con 403, así que
    // no se ofrecen. Las tarjetas sí van con `edit` y no se tocan aquí.
    val canManage = board.permissions.manage

    if (stacks.isEmpty()) {
        if (searchQuery.isNotBlank()) {
            NoSearchResultsContent(query = searchQuery.trim())
        } else {
            EmptyListsContent(onAddStack = onAddStack, canManage = canManage)
        }
        return
    }

    // Track visible stacks for image loading. Keyed on board.id so the set
    // resets when switching boards (this composable is reused) instead of
    // accumulating stale stack ids from previous boards (A11).
    val visibleStackIds = remember(board.id) { mutableStateListOf<Int>() }

    // Load images for visible stacks
    LaunchedEffect(visibleStackIds.toList()) {
        visibleStackIds.forEach { stackId ->
            val stack = stacks.find { it.id == stackId }
            val needsLoading = stack?.cards?.any { card ->
                (card.attachmentCount ?: 0) > 0 && card.attachments.isNullOrEmpty()
            } ?: false
            if (needsLoading) {
                onLoadStackImages?.invoke(stackId)
            }
        }
    }

    // Maintain local state for all cards grouped by stack
    var cardsByStack by remember(stacks) {
        mutableStateOf(
            stacks.associate { stack ->
                stack.id to stack.cards.sortedWith(cardBoardOrder) // F26
            }
        )
    }

    // Update local state when stacks change from outside
    LaunchedEffect(stacks) {
        cardsByStack = stacks.associate { stack ->
            stack.id to stack.cards.sortedWith(cardBoardOrder) // F26
        }
    }

    // Track container width to calculate phone column width
    var containerWidthPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current

    // Calculate actual column width
    val actualColumnWidth = remember(useHorizontalScroll, containerWidthPx, columnWidth) {
        if (useHorizontalScroll) {
            columnWidth.dp
        } else {
            with(density) {
                (containerWidthPx.toDp() - 48.dp).coerceAtLeast(280.dp)
            }
        }
    }

    // Arrastrar columnas por la cabecera sólo con `manage` (sin él el servidor da 403) y sólo si
    // caben al menos dos a la vez. En el teléfono cada columna ocupa la pantalla: arrastrarla hacia
    // la derecha disparaba el autoscroll y acababa al final del tablero (Pixel 6a, 2026-10-08). Ahí
    // se reordena con ⋮ → «Reorder lists», como en el iPhone.
    val canDragColumns = canManage && with(density) {
        containerWidthPx.toDp() >= actualColumnWidth * 2
    }

    // LazyRow state
    val lazyRowState = rememberLazyListState()

    // Local mutable copy of stacks for column reorder
    var localStacks by remember(stacks) { mutableStateOf(stacks) }
    LaunchedEffect(stacks) { localStacks = stacks }

    // Kanban reorder state — ONE state for the entire board
    val kanbanState = rememberKanbanReorderState<Card>(
        boardListState = lazyRowState,
        onCardReorder = { fromColumnKey, fromIndex, toColumnKey, toIndex ->
            // Local UI reorder only — no API calls here
            val fromStackId = fromColumnKey as Int
            val toStackId = toColumnKey as Int

            val newCardsByStack = cardsByStack.toMutableMap()

            // Remove from source stack
            val sourceCards = newCardsByStack[fromStackId]?.toMutableList() ?: return@rememberKanbanReorderState
            if (fromIndex !in sourceCards.indices) return@rememberKanbanReorderState
            val movedCard = sourceCards.removeAt(fromIndex)
            newCardsByStack[fromStackId] = sourceCards

            // Add to target stack at index
            val targetCards = newCardsByStack[toStackId]?.toMutableList() ?: mutableListOf()
            val safeIndex = toIndex.coerceIn(0, targetCards.size)
            targetCards.add(safeIndex, movedCard)
            newCardsByStack[toStackId] = targetCards

            cardsByStack = newCardsByStack
        },
        onColumnReorder = { fromIndex, toIndex ->
            // Local UI reorder only — no API calls here
            if (fromIndex in localStacks.indices && toIndex in localStacks.indices) {
                localStacks = localStacks.toMutableList().apply {
                    add(toIndex, removeAt(fromIndex))
                }
            }
        },
        onCardDrop = { card, fromColumnKey, toColumnKey, toIndex ->
            // Called once when drag ends — sync with server
            val fromStackId = fromColumnKey as Int
            val toStackId = toColumnKey as Int
            onCardMoved?.invoke(card, fromStackId, toStackId, toIndex)
        },
        onColumnDrop = {
            // Called once when column drag ends — sync with server
            onStacksReordered?.invoke(localStacks)
        }
    )

    // ONE container wrapping the entire board — KanOne pattern
    KanbanReorderContainer(
        state = kanbanState,
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                containerWidthPx = size.width
            },
        cardDragOverlay = { card ->
            // Drag overlay for cards
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 8.dp,
                tonalElevation = 4.dp
            ) {
                CardItem(
                    card = card,
                    authHeader = authHeader,
                    serverUrl = serverUrl,
                    currentUserId = currentUserId,
                    boardId = board.id,
                    isCompact = isCompactMode,
                    showImages = showCardCoverImages,
                    cardMenuActions = null,
                    onClick = { }
                )
            }
        },
        columnDragOverlay = { columnKey ->
            // Drag overlay for columns
            val columnStackId = columnKey as Int
            val stack = localStacks.find { it.id == columnStackId }
            val stackCards = cardsByStack[columnStackId] ?: emptyList()
            if (stack != null) {
                StackColumnCard(
                    bottomPadding = bottomPadding,
                    stack = stack,
                    cards = stackCards,
                    kanbanState = null,
                    boardId = board.id,
                    boardColor = boardColor,
                    authHeader = authHeader,
                    serverUrl = serverUrl,
                    currentUserId = currentUserId,
                    isCompactMode = isCompactMode,
                    showCardCoverImages = showCardCoverImages,
                    isDragDropEnabled = false,
                    stacksReady = stacksReady,
                    columnWidth = actualColumnWidth,
                    onCardClick = { },
                    onAddCard = { },
                    onRenameStack = { },
                    onArchiveAllCards = { },
                    onDeleteStack = { },
                    isOverlay = true
                )
            }
        }
    ) {
        // Main content — LazyRow with stacks
        LazyRow(
            state = lazyRowState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(
                count = localStacks.size,
                // Stable identity per stack so reordering/animation state and the
                // per-item LaunchedEffect follow the stack, not the list index (A11).
                key = { index -> localStacks[index].id }
            ) { stackIndex ->
                val stack = localStacks[stackIndex]

                LaunchedEffect(stack.id) {
                    if (!visibleStackIds.contains(stack.id)) {
                        visibleStackIds.add(stack.id)
                    }
                }

                // Ghost alpha for dragged column
                val isColumnDragged = kanbanState.isDraggingColumn &&
                    kanbanState.draggedColumnKey == stack.id
                val ghostAlpha by animateFloatAsState(
                    targetValue = if (isColumnDragged) 0.05f else 1f,
                    animationSpec = tween(durationMillis = 150),
                    label = "columnGhostAlpha"
                )

                StackColumnCard(
                    bottomPadding = bottomPadding,
                    stack = stack,
                    cards = cardsByStack[stack.id] ?: emptyList(),
                    kanbanState = if (isDragDropEnabled) kanbanState else null,
                    stackIndex = stackIndex,
                    boardId = board.id,
                    boardColor = boardColor,
                    authHeader = authHeader,
                    serverUrl = serverUrl,
                    currentUserId = currentUserId,
                    isCompactMode = isCompactMode,
                    showCardCoverImages = showCardCoverImages,
                    isDragDropEnabled = isDragDropEnabled,
                    stacksReady = stacksReady,
                    columnWidth = actualColumnWidth,
                    ghostAlpha = ghostAlpha,
                    onCardClick = onCardClick,
                    onAddCard = { onAddCard(stack) },
                    canManage = canManage,
                    canDragColumn = canDragColumns,
                    onRenameStack = { onRenameStack(stack) },
                    onArchiveAllCards = { onArchiveAllCards(stack) },
                    onDeleteStack = { onDeleteStack(stack) },
                    cardMenuActions = cardMenuActions
                )
            }
        }
    }
}

@Preview
@Composable
private fun BoardTabsContentPreview() {
    MaterialTheme {
        val sampleStacks = listOf(
            DeckPreviewData.sampleStack,
            DeckPreviewData.sampleStackEmpty,
            DeckPreviewData.sampleStackDone,
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            BoardTabsContent(
                board = DeckPreviewData.sampleBoard,
                stacks = sampleStacks,
                authHeader = "",
                serverUrl = "",
                isCompactMode = false,
                useHorizontalScroll = true,
                onCardClick = { },
                onAddCard = { },
                onAddStack = { },
                onRenameStack = { },
                onArchiveAllCards = { },
                onDeleteStack = { }
            )
        }
    }
}

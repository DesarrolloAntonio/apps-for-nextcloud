package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardMenuActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.stack.EmptyListsContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.stack.StackColumnCard
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.mohamedrejeb.compose.dnd.annotation.ExperimentalDndApi
import com.mohamedrejeb.compose.dnd.reorder.ReorderContainer
import com.mohamedrejeb.compose.dnd.reorder.rememberReorderState

/**
 * Displays board content with horizontal scrolling stack columns.
 * Uses LazyRow for both phone and tablet with different column widths.
 * - Phone: Column width = screen width - padding (one column visible at a time)
 * - Tablet: Column width = 300dp (multiple columns visible)
 *
 * Uses compose-dnd for drag & drop reordering within and between visible stacks.
 * When dragging near screen edges, shows an overlay with non-visible stacks.
 * Drag starts on long press to allow normal scrolling.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalDndApi::class)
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
    useHorizontalScroll: Boolean = true, // true = tablet mode (300dp columns), false = phone mode (full width columns)
    columnWidth: Int = 300, // Column width in dp for tablet mode
    onCardClick: (Card) -> Unit,
    onAddCard: (Stack) -> Unit,
    onAddStack: () -> Unit,
    onCardMoved: ((card: Card, fromStackId: Int, toStackId: Int, newIndex: Int) -> Unit)? = null,
    onRenameStack: (Stack) -> Unit,
    onArchiveAllCards: (Stack) -> Unit,
    onDeleteStack: (Stack) -> Unit,
    cardMenuActions: CardMenuActions? = null,
    onLoadStackImages: ((stackId: Int) -> Unit)? = null
) {
    if (stacks.isEmpty()) {
        EmptyListsContent(onAddStack = onAddStack)
        return
    }

    // Track visible stacks for image loading
    val visibleStackIds = remember { mutableStateListOf<Int>() }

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
                stack.id to stack.cards.sortedBy { it.order }
            }
        )
    }

    // Update local state when stacks change from outside
    LaunchedEffect(stacks) {
        cardsByStack = stacks.associate { stack ->
            stack.id to stack.cards.sortedBy { it.order }
        }
    }

    // Reorder state for compose-dnd - shared across all stacks
    // dragAfterLongPress = true allows normal scrolling, drag starts only on long press
    val reorderState = rememberReorderState<Card>(dragAfterLongPress = true)

    // Track container width to calculate phone column width
    var containerWidthPx by remember { mutableStateOf(0) }
    val density = LocalDensity.current

    // Calculate actual column width
    val actualColumnWidth = remember(useHorizontalScroll, containerWidthPx, columnWidth) {
        if (useHorizontalScroll) {
            // Tablet mode: use fixed column width
            columnWidth.dp
        } else {
            // Phone mode: full width minus horizontal padding (32dp total = 16dp each side)
            with(density) {
                (containerWidthPx.toDp() - 48.dp).coerceAtLeast(280.dp)
            }
        }
    }

    // LazyRow state
    val lazyRowState = rememberLazyListState()

    // Track drag state and pointer position for overlay
    val isDragging by remember {
        derivedStateOf { reorderState.dndState.draggedItem != null }
    }

    var pointerPositionX by remember { mutableStateOf(0f) }

    // Hot edge zones for showing overlay (in pixels)
    val hotEdgeZone = with(density) { 80.dp.toPx() }

    // Determine which overlay to show based on pointer position
    val showLeftOverlay by remember(isDragging, pointerPositionX, containerWidthPx) {
        derivedStateOf {
            isDragging && pointerPositionX > 0 && pointerPositionX < hotEdgeZone
        }
    }

    val showRightOverlay by remember(isDragging, pointerPositionX, containerWidthPx) {
        derivedStateOf {
            isDragging && containerWidthPx > 0 && pointerPositionX > containerWidthPx - hotEdgeZone
        }
    }

    // Calculate visible stack indices
    val firstVisibleStackIndex by remember {
        derivedStateOf { lazyRowState.firstVisibleItemIndex }
    }

    val lastVisibleStackIndex by remember {
        derivedStateOf {
            val layoutInfo = lazyRowState.layoutInfo
            if (layoutInfo.visibleItemsInfo.isEmpty()) {
                firstVisibleStackIndex
            } else {
                layoutInfo.visibleItemsInfo.last().index
            }
        }
    }

    // Filter stacks for each overlay
    val leftStacks by remember(stacks, firstVisibleStackIndex) {
        derivedStateOf {
            stacks.take(firstVisibleStackIndex)
        }
    }

    val rightStacks by remember(stacks, lastVisibleStackIndex) {
        derivedStateOf {
            if (lastVisibleStackIndex < stacks.lastIndex) {
                stacks.drop(lastVisibleStackIndex + 1)
            } else {
                emptyList()
            }
        }
    }

    // Helper function to find which stack contains a card
    fun findStackIdForCard(card: Card): Int? {
        return cardsByStack.entries.find { (_, stackCards) ->
            stackCards.any { it.id == card.id }
        }?.key
    }

    // Helper function to move card to a stack (for overlay drops)
    fun moveCardToStack(draggedCard: Card, targetStack: Stack) {
        val fromStackId = findStackIdForCard(draggedCard) ?: return

        val newCardsByStack = cardsByStack.toMutableMap()

        // Remove from source stack
        val sourceCards = newCardsByStack[fromStackId]?.toMutableList() ?: return
        val removed = sourceCards.removeAll { it.id == draggedCard.id }
        if (!removed) return
        newCardsByStack[fromStackId] = sourceCards

        // Add to target stack at end
        val targetCards = newCardsByStack[targetStack.id]?.toMutableList() ?: mutableListOf()
        targetCards.add(draggedCard)
        newCardsByStack[targetStack.id] = targetCards

        cardsByStack = newCardsByStack

        // Notify about cross-stack move
        onCardMoved?.invoke(draggedCard, fromStackId, targetStack.id, targetCards.size - 1)
    }

    // Wrap everything in ReorderContainer for drag & drop
    ReorderContainer(
        state = reorderState,
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                containerWidthPx = size.width
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        // Track position when drag is in progress
                        if (reorderState.dndState.draggedItem != null) {
                            event.changes.firstOrNull()?.let { change ->
                                pointerPositionX = change.position.x
                            }
                        }
                    }
                }
            }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Main content - LazyRow with stacks
            LazyRow(
                state = lazyRowState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(
                    items = stacks,
                    key = { it.id }
                ) { stack ->
                    LaunchedEffect(stack.id) {
                        if (!visibleStackIds.contains(stack.id)) {
                            visibleStackIds.add(stack.id)
                        }
                    }

                    StackColumnCard(
                        stack = stack,
                        cards = cardsByStack[stack.id] ?: emptyList(),
                        allCardsByStack = cardsByStack,
                        reorderState = reorderState,
                        boardId = board.id,
                        authHeader = authHeader,
                        serverUrl = serverUrl,
                        currentUserId = currentUserId,
                        isCompactMode = isCompactMode,
                        showCardCoverImages = showCardCoverImages,
                        isDragDropEnabled = isDragDropEnabled,
                        stacksReady = stacksReady,
                        columnWidth = actualColumnWidth,
                        onCardClick = onCardClick,
                        onAddCard = { onAddCard(stack) },
                        onCardsChanged = { newCardsByStack ->
                            cardsByStack = newCardsByStack
                        },
                        onCardMoved = onCardMoved,
                        onRenameStack = { onRenameStack(stack) },
                        onArchiveAllCards = { onArchiveAllCards(stack) },
                        onDeleteStack = { onDeleteStack(stack) },
                        cardMenuActions = cardMenuActions
                    )
                }
            }

            // Left overlay - shows stacks to the left of visible area
            StackSelectorOverlay(
                isVisible = showLeftOverlay,
                side = OverlaySide.Left,
                stacks = leftStacks,
                dndState = reorderState.dndState,
                onStackSelected = { targetStack ->
                    reorderState.dndState.draggedItem?.data?.let { draggedCard ->
                        moveCardToStack(draggedCard, targetStack)
                    }
                },
                modifier = Modifier.align(Alignment.CenterStart)
            )

            // Right overlay - shows stacks to the right of visible area
            StackSelectorOverlay(
                isVisible = showRightOverlay,
                side = OverlaySide.Right,
                stacks = rightStacks,
                dndState = reorderState.dndState,
                onStackSelected = { targetStack ->
                    reorderState.dndState.draggedItem?.data?.let { draggedCard ->
                        moveCardToStack(draggedCard, targetStack)
                    }
                },
                modifier = Modifier.align(Alignment.CenterEnd)
            )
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

package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardMenuActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.stack.EmptyListsContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.stack.StackColumnCard
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.mohamedrejeb.compose.dnd.reorder.ReorderContainer
import com.mohamedrejeb.compose.dnd.reorder.rememberReorderState

/**
 * Displays board content with horizontal scrolling stack columns (like iOS).
 * - Phone: ViewPager-style, one stack per screen with swipe navigation
 * - Tablet: Horizontal scroll with multiple visible columns
 *
 * Uses compose-dnd for drag & drop reordering within and between stacks.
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
    useHorizontalScroll: Boolean = true, // true = horizontal scroll (tablet), false = pager (phone)
    columnWidth: Int = 300, // Column width in dp for horizontal scroll mode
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
    // Key is stackId, value is list of cards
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
    val reorderState = rememberReorderState<Card>()

    // Wrap everything in ReorderContainer for drag & drop
    ReorderContainer(
        state = reorderState,
        modifier = Modifier.fillMaxSize()
    ) {
        if (useHorizontalScroll) {
            // Tablet: Horizontal scroll with multiple visible columns (like iOS)
            HorizontalScrollContent(
                stacks = stacks,
                cardsByStack = cardsByStack,
                reorderState = reorderState,
                board = board,
                authHeader = authHeader,
                serverUrl = serverUrl,
                currentUserId = currentUserId,
                isCompactMode = isCompactMode,
                showCardCoverImages = showCardCoverImages,
                isDragDropEnabled = isDragDropEnabled,
                stacksReady = stacksReady,
                columnWidth = columnWidth,
                onCardClick = onCardClick,
                onAddCard = onAddCard,
                onCardsChanged = { newCardsByStack ->
                    cardsByStack = newCardsByStack
                },
                onCardMoved = onCardMoved,
                onRenameStack = onRenameStack,
                onArchiveAllCards = onArchiveAllCards,
                onDeleteStack = onDeleteStack,
                cardMenuActions = cardMenuActions,
                onStackVisible = { stackId ->
                    if (!visibleStackIds.contains(stackId)) {
                        visibleStackIds.add(stackId)
                    }
                }
            )
        } else {
            // Phone: ViewPager-style, one stack per screen
            PagerContent(
                stacks = stacks,
                cardsByStack = cardsByStack,
                reorderState = reorderState,
                board = board,
                authHeader = authHeader,
                serverUrl = serverUrl,
                currentUserId = currentUserId,
                isCompactMode = isCompactMode,
                showCardCoverImages = showCardCoverImages,
                isDragDropEnabled = isDragDropEnabled,
                stacksReady = stacksReady,
                onCardClick = onCardClick,
                onAddCard = onAddCard,
                onCardsChanged = { newCardsByStack ->
                    cardsByStack = newCardsByStack
                },
                onCardMoved = onCardMoved,
                onRenameStack = onRenameStack,
                onArchiveAllCards = onArchiveAllCards,
                onDeleteStack = onDeleteStack,
                cardMenuActions = cardMenuActions,
                onStackVisible = { stackId ->
                    visibleStackIds.clear()
                    visibleStackIds.add(stackId)
                }
            )
        }
    }
}

/**
 * Horizontal scroll layout for tablets - shows multiple stack columns
 */
@Composable
private fun HorizontalScrollContent(
    stacks: List<Stack>,
    cardsByStack: Map<Int, List<Card>>,
    reorderState: com.mohamedrejeb.compose.dnd.reorder.ReorderState<Card>,
    board: Board,
    authHeader: String,
    serverUrl: String,
    currentUserId: String?,
    isCompactMode: Boolean,
    showCardCoverImages: Boolean,
    isDragDropEnabled: Boolean,
    stacksReady: Boolean,
    columnWidth: Int,
    onCardClick: (Card) -> Unit,
    onAddCard: (Stack) -> Unit,
    onCardsChanged: (Map<Int, List<Card>>) -> Unit,
    onCardMoved: ((card: Card, fromStackId: Int, toStackId: Int, newIndex: Int) -> Unit)?,
    onRenameStack: (Stack) -> Unit,
    onArchiveAllCards: (Stack) -> Unit,
    onDeleteStack: (Stack) -> Unit,
    cardMenuActions: CardMenuActions?,
    onStackVisible: (Int) -> Unit
) {
    val listState = rememberLazyListState()

    LazyRow(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(
            items = stacks,
            key = { it.id }
        ) { stack ->
            LaunchedEffect(stack.id) {
                onStackVisible(stack.id)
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
                columnWidth = columnWidth.dp,
                onCardClick = onCardClick,
                onAddCard = { onAddCard(stack) },
                onCardsChanged = onCardsChanged,
                onCardMoved = onCardMoved,
                onRenameStack = { onRenameStack(stack) },
                onArchiveAllCards = { onArchiveAllCards(stack) },
                onDeleteStack = { onDeleteStack(stack) },
                cardMenuActions = cardMenuActions
            )
        }
    }
}

/**
 * ViewPager-style layout for phones - one stack per screen with swipe
 */
@Composable
private fun PagerContent(
    stacks: List<Stack>,
    cardsByStack: Map<Int, List<Card>>,
    reorderState: com.mohamedrejeb.compose.dnd.reorder.ReorderState<Card>,
    board: Board,
    authHeader: String,
    serverUrl: String,
    currentUserId: String?,
    isCompactMode: Boolean,
    showCardCoverImages: Boolean,
    isDragDropEnabled: Boolean,
    stacksReady: Boolean,
    onCardClick: (Card) -> Unit,
    onAddCard: (Stack) -> Unit,
    onCardsChanged: (Map<Int, List<Card>>) -> Unit,
    onCardMoved: ((card: Card, fromStackId: Int, toStackId: Int, newIndex: Int) -> Unit)?,
    onRenameStack: (Stack) -> Unit,
    onArchiveAllCards: (Stack) -> Unit,
    onDeleteStack: (Stack) -> Unit,
    cardMenuActions: CardMenuActions?,
    onStackVisible: (Int) -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { stacks.size })

    // Notify when current page changes
    LaunchedEffect(pagerState.currentPage) {
        stacks.getOrNull(pagerState.currentPage)?.let { stack ->
            onStackVisible(stack.id)
        }
    }

    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp),
        pageSpacing = 16.dp
    ) { page ->
        val stack = stacks[page]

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
            columnWidth = null, // Full width in pager mode
            onCardClick = onCardClick,
            onAddCard = { onAddCard(stack) },
            onCardsChanged = onCardsChanged,
            onCardMoved = onCardMoved,
            onRenameStack = { onRenameStack(stack) },
            onArchiveAllCards = { onArchiveAllCards(stack) },
            onDeleteStack = { onDeleteStack(stack) },
            cardMenuActions = cardMenuActions
        )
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

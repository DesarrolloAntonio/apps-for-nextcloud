package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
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

/**
 * Displays board content with horizontal scrolling stack columns (like iOS).
 * - Phone: ViewPager-style, one stack per screen with swipe navigation
 * - Tablet: Horizontal scroll with multiple visible columns
 *
 * This is a pure UI component - stacks should already be filtered by the ViewModel.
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

    Box(modifier = Modifier.fillMaxSize()) {
        if (useHorizontalScroll) {
            // Tablet: Horizontal scroll with multiple visible columns (like iOS)
            HorizontalScrollContent(
                stacks = stacks,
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

        // FAB for adding new stack
        AddStackFab(onAddStack = onAddStack)
    }
}

/**
 * Horizontal scroll layout for tablets - shows multiple stack columns
 */
@Composable
private fun HorizontalScrollContent(
    stacks: List<Stack>,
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
            onCardMoved = onCardMoved,
            onRenameStack = { onRenameStack(stack) },
            onArchiveAllCards = { onArchiveAllCards(stack) },
            onDeleteStack = { onDeleteStack(stack) },
            cardMenuActions = cardMenuActions
        )
    }
}

/**
 * Simple FAB for adding new stacks
 */
@Composable
private fun BoxScope.AddStackFab(onAddStack: () -> Unit) {
    FloatingActionButton(
        onClick = onAddStack,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(16.dp),
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shape = RoundedCornerShape(16.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.Add,
            contentDescription = "Add stack"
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

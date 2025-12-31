package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.stack

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredItems
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardItem
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardMenuActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.EmptyCardsContent
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import sh.calvin.reorderable.rememberReorderableLazyStaggeredGridState

@Composable
fun StackColumn(
    stack: Stack,
    authHeader: String,
    serverUrl: String,
    currentUserId: String? = null,
    boardId: Int = 0,
    isCompactMode: Boolean,
    showCardCoverImages: Boolean = true,
    isDragDropEnabled: Boolean = true,
    stacksReady: Boolean = true,
    useGridLayout: Boolean = false,
    gridColumns: Int = 2,
    onCardClick: (Card) -> Unit,
    onAddCard: () -> Unit,
    onCardMoved: ((card: Card, fromStackId: Int, toStackId: Int, newIndex: Int) -> Unit)? = null,
    cardMenuActions: CardMenuActions? = null
) {
    var localCards by remember(stack.id) {
        mutableStateOf(stack.cards.sortedBy { it.order })
    }

    var pendingMove by remember { mutableStateOf<Pair<Card, Int>?>(null) }

    LaunchedEffect(stack.cards) {
        localCards = stack.cards.sortedBy { it.order }
        pendingMove = null
    }

    // Only show empty state if stacksReady is true (data has loaded)
    val showEmptyState = localCards.isEmpty() && stacksReady

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        if (showEmptyState) {
            EmptyCardsContent(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 80.dp),
                onAddCard = onAddCard
            )
        } else if (useGridLayout && isDragDropEnabled && onCardMoved != null) {
            // Staggered grid layout with drag & drop support
            val lazyStaggeredGridState = rememberLazyStaggeredGridState()
            var isDraggingAny by remember { mutableStateOf(false) }

            val reorderableState = rememberReorderableLazyStaggeredGridState(
                lazyStaggeredGridState = lazyStaggeredGridState,
                onMove = { from, to ->
                    val mutableList = localCards.toMutableList()
                    val movedCard = mutableList.removeAt(from.index)
                    mutableList.add(to.index, movedCard)
                    localCards = mutableList

                    pendingMove = movedCard to to.index
                }
            )

            LazyVerticalStaggeredGrid(
                state = lazyStaggeredGridState,
                columns = StaggeredGridCells.Fixed(gridColumns),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = 88.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalItemSpacing = 12.dp
            ) {
                staggeredItems(
                    items = localCards,
                    key = { it.id }
                ) { card ->
                    ReorderableItem(
                        state = reorderableState,
                        key = card.id
                    ) { isDragging ->
                        LaunchedEffect(isDragging) {
                            if (isDragging && !isDraggingAny) {
                                isDraggingAny = true
                            } else if (!isDragging && isDraggingAny) {
                                isDraggingAny = false
                                pendingMove?.let { (movedCard, finalIndex) ->
                                    onCardMoved(movedCard, stack.id, stack.id, finalIndex)
                                }
                                pendingMove = null
                            }
                        }

                        val elevation by animateDpAsState(
                            targetValue = if (isDragging) 6.dp else 0.dp,
                            animationSpec = tween(200),
                            label = "elevation"
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DragIndicator,
                                contentDescription = "Drag to reorder",
                                modifier = Modifier
                                    .draggableHandle()
                                    .size(24.dp),
                                tint = if (isDragging) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                }
                            )

                            Box(
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .shadow(
                                            elevation = elevation,
                                            shape = RoundedCornerShape(16.dp),
                                            spotColor = if (isDragging) {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                                            } else {
                                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                                            }
                                        ),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    CardItem(
                                        card = card,
                                        authHeader = authHeader,
                                        serverUrl = serverUrl,
                                        currentUserId = currentUserId,
                                        boardId = boardId,
                                        isCompact = isCompactMode,
                                        showImages = showCardCoverImages,
                                        cardMenuActions = cardMenuActions,
                                        onClick = {
                                            if (!isDragging) {
                                                onCardClick(card)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else if (isDragDropEnabled && onCardMoved != null) {
            // List layout with drag & drop support
            val lazyListState = rememberLazyListState()
            var isDraggingAny by remember { mutableStateOf(false) }

            val reorderableState = rememberReorderableLazyListState(
                lazyListState = lazyListState,
                onMove = { from, to ->
                    val mutableList = localCards.toMutableList()
                    val movedCard = mutableList.removeAt(from.index)
                    mutableList.add(to.index, movedCard)
                    localCards = mutableList

                    pendingMove = movedCard to to.index
                }
            )

            LazyColumn(
                state = lazyListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = 88.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    items = localCards,
                    key = { it.id }
                ) { card ->
                    ReorderableItem(
                        state = reorderableState,
                        key = card.id
                    ) { isDragging ->
                        LaunchedEffect(isDragging) {
                            if (isDragging && !isDraggingAny) {
                                isDraggingAny = true
                            } else if (!isDragging && isDraggingAny) {
                                isDraggingAny = false
                                pendingMove?.let { (movedCard, finalIndex) ->
                                    onCardMoved(movedCard, stack.id, stack.id, finalIndex)
                                }
                                pendingMove = null
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DragIndicator,
                                contentDescription = "Drag to reorder",
                                modifier = Modifier
                                    .draggableHandle()
                                    .size(24.dp),
                                tint = if (isDragging) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                }
                            )

                            Box(
                                modifier = Modifier.weight(1f)
                            ) {
                                val elevation by animateDpAsState(
                                    targetValue = if (isDragging) 6.dp else 0.dp,
                                    animationSpec = tween(200),
                                    label = "elevation"
                                )

                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .shadow(
                                            elevation = elevation,
                                            shape = RoundedCornerShape(16.dp),
                                            spotColor = if (isDragging) {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                                            } else {
                                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                                            }
                                        ),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    CardItem(
                                        card = card,
                                        authHeader = authHeader,
                                        serverUrl = serverUrl,
                                        currentUserId = currentUserId,
                                        boardId = boardId,
                                        isCompact = isCompactMode,
                                        showImages = showCardCoverImages,
                                        cardMenuActions = cardMenuActions,
                                        onClick = {
                                            if (!isDragging) {
                                                onCardClick(card)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else if (useGridLayout) {
            // Staggered grid layout without drag & drop
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(gridColumns),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = 88.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalItemSpacing = 12.dp
            ) {
                staggeredItems(
                    items = localCards,
                    key = { it.id }
                ) { card ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        CardItem(
                            card = card,
                            authHeader = authHeader,
                            serverUrl = serverUrl,
                            currentUserId = currentUserId,
                            boardId = boardId,
                            isCompact = isCompactMode,
                            showImages = showCardCoverImages,
                            cardMenuActions = cardMenuActions,
                            onClick = { onCardClick(card) }
                        )
                    }
                }
            }
        } else {
            // Standard list layout
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = 88.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    items = localCards,
                    key = { it.id }
                ) { card ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        CardItem(
                            card = card,
                            authHeader = authHeader,
                            serverUrl = serverUrl,
                            currentUserId = currentUserId,
                            boardId = boardId,
                            isCompact = isCompactMode,
                            showImages = showCardCoverImages,
                            cardMenuActions = cardMenuActions,
                            onClick = { onCardClick(card) }
                        )
                    }
                }
            }
        }
    }
}


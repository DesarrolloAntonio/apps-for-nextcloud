package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.stack

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.EmptyCardsContent
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardItem
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardMenuActions
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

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
    onCardClick: (Card) -> Unit,
    onAddCard: () -> Unit,
    onAddStack: () -> Unit = {},
    onCardMoved: ((card: Card, fromStackId: Int, toStackId: Int, newIndex: Int) -> Unit)? = null,
    cardMenuActions: CardMenuActions? = null
) {
    // Keep local state for cards during drag
    var localCards by remember(stack.id, stack.cards) {
        mutableStateOf(stack.cards.sortedBy { it.order })
    }

    // Track the pending move to execute when drag ends
    var pendingMove by remember { mutableStateOf<Pair<Card, Int>?>(null) }

    // Update local cards when stack changes
    LaunchedEffect(stack.cards) {
        localCards = stack.cards.sortedBy { it.order }
        pendingMove = null
    }

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        if (localCards.isEmpty()) {
            EmptyCardsContent(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 80.dp),
                onAddCard = onAddCard
            )
        } else if (isDragDropEnabled && onCardMoved != null) {
            // Reorderable list with drag & drop
            val lazyListState = rememberLazyListState()
            var isDraggingAny by remember { mutableStateOf(false) }

            val reorderableState = rememberReorderableLazyListState(
                lazyListState = lazyListState,
                onMove = { from, to ->
                    // Only update visual state during drag
                    val mutableList = localCards.toMutableList()
                    val movedCard = mutableList.removeAt(from.index)
                    mutableList.add(to.index, movedCard)
                    localCards = mutableList

                    // Store the move info for when drag ends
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
                        // Track drag state and call onCardMoved when dragging stops
                        LaunchedEffect(isDragging) {
                            if (isDragging && !isDraggingAny) {
                                isDraggingAny = true
                            } else if (!isDragging && isDraggingAny) {
                                isDraggingAny = false
                                // Call the API with the final position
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
                            // Drag handle
                            Icon(
                                imageVector = Icons.Default.DragIndicator,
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
        } else {
            // Simple list without drag & drop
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

        // Expandable FAB Menu
        var fabExpanded by remember { mutableStateOf(false) }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Menu items (shown when expanded)
            AnimatedVisibility(
                visible = fabExpanded,
                enter = fadeIn(animationSpec = tween(200)) + 
                        slideInVertically(
                            animationSpec = tween(200),
                            initialOffsetY = { it / 2 }
                        ),
                exit = fadeOut(animationSpec = tween(150)) + 
                       slideOutVertically(
                           animationSpec = tween(150),
                           targetOffsetY = { it / 2 }
                       )
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Add List option
                    SmallFloatingActionButton(
                        onClick = {
                            fabExpanded = false
                            onAddStack()
                        },
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Add list"
                            )
                            Text("Add List", fontWeight = FontWeight.Medium)
                        }
                    }

                    // Add Card option
                    SmallFloatingActionButton(
                        onClick = {
                            fabExpanded = false
                            onAddCard()
                        },
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Add card"
                            )
                            Text("Add Card", fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            // Main FAB
            FloatingActionButton(
                onClick = { fabExpanded = !fabExpanded },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(
                    imageVector = if (fabExpanded) Icons.Default.Close else Icons.Default.Add,
                    contentDescription = if (fabExpanded) "Close menu" else "Add"
                )
            }
        }
    }
}


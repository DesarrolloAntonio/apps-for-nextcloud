package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.stack

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardItem
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardMenuActions
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.mohamedrejeb.compose.dnd.annotation.ExperimentalDndApi
import com.mohamedrejeb.compose.dnd.drag.DropStrategy
import com.mohamedrejeb.compose.dnd.drop.dropTarget
import com.mohamedrejeb.compose.dnd.reorder.ReorderState
import com.mohamedrejeb.compose.dnd.reorder.ReorderableItem

/**
 * A stack column card component that displays a stack with its header, cards list, and add button.
 * This is the iOS-style column layout used in horizontal scroll and pager layouts.
 *
 * Uses compose-dnd for drag & drop:
 * - ReorderableItem for each card (drag source + reorder target)
 * - dropTarget on the stack for receiving cards from other stacks
 */
@OptIn(ExperimentalDndApi::class)
@Composable
fun StackColumnCard(
    stack: Stack,
    cards: List<Card>,
    allCardsByStack: Map<Int, List<Card>>,
    reorderState: ReorderState<Card>,
    boardId: Int,
    authHeader: String,
    serverUrl: String,
    currentUserId: String? = null,
    isCompactMode: Boolean,
    showCardCoverImages: Boolean = true,
    isDragDropEnabled: Boolean = true,
    stacksReady: Boolean = true,
    columnWidth: Dp = 300.dp,
    onCardClick: (Card) -> Unit,
    onAddCard: () -> Unit,
    onCardsChanged: (Map<Int, List<Card>>) -> Unit,
    onCardMoved: ((card: Card, fromStackId: Int, toStackId: Int, newIndex: Int) -> Unit)? = null,
    onRenameStack: () -> Unit,
    onArchiveAllCards: () -> Unit,
    onDeleteStack: () -> Unit,
    cardMenuActions: CardMenuActions? = null
) {
    val showEmptyState = cards.isEmpty() && stacksReady
    val lazyListState = rememberLazyListState()

    // Helper function to find which stack contains a card
    fun findStackIdForCard(card: Card): Int? {
        return allCardsByStack.entries.find { (_, stackCards) ->
            stackCards.any { it.id == card.id }
        }?.key
    }

    // Helper function to move card between stacks or reorder within stack
    fun moveCard(draggedCard: Card, toStackId: Int, toIndex: Int) {
        val fromStackId = findStackIdForCard(draggedCard) ?: return

        val newCardsByStack = allCardsByStack.toMutableMap()

        // Remove from source stack
        val sourceCards = newCardsByStack[fromStackId]?.toMutableList() ?: return
        val removed = sourceCards.removeAll { it.id == draggedCard.id }
        if (!removed) return
        newCardsByStack[fromStackId] = sourceCards

        // Add to target stack at index
        val targetCards = newCardsByStack[toStackId]?.toMutableList() ?: mutableListOf()
        val safeIndex = toIndex.coerceIn(0, targetCards.size)
        targetCards.add(safeIndex, draggedCard)
        newCardsByStack[toStackId] = targetCards

        onCardsChanged(newCardsByStack)

        // Notify about cross-stack move for API sync
        if (fromStackId != toStackId) {
            onCardMoved?.invoke(draggedCard, fromStackId, toStackId, safeIndex)
        }
    }

    Surface(
        modifier = Modifier
            .width(columnWidth)
            .fillMaxHeight()
            .padding(vertical = 8.dp)
            // Drop target for receiving cards from other stacks (drop at end)
            .dropTarget(
                key = "stack_${stack.id}",
                state = reorderState.dndState,
                dropAnimationEnabled = false,
                onDragEnter = { state ->
                    val draggedCard = state.data
                    val fromStackId = findStackIdForCard(draggedCard)

                    // Only handle if coming from a different stack
                    if (fromStackId != null && fromStackId != stack.id) {
                        moveCard(draggedCard, stack.id, cards.size)
                    }
                }
            ),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
        ) {
            // Stack header
            StackHeader(
                stack = stack,
                cardCount = cards.size,
                onRenameStack = onRenameStack,
                onArchiveAllCards = onArchiveAllCards,
                onDeleteStack = onDeleteStack
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Cards list
            if (showEmptyState) {
                EmptyStackContent(
                    modifier = Modifier.weight(1f),
                    onAddCard = onAddCard
                )
            } else if (isDragDropEnabled) {
                DraggableCardsList(
                    cards = cards,
                    stack = stack,
                    allCardsByStack = allCardsByStack,
                    reorderState = reorderState,
                    lazyListState = lazyListState,
                    boardId = boardId,
                    authHeader = authHeader,
                    serverUrl = serverUrl,
                    currentUserId = currentUserId,
                    isCompactMode = isCompactMode,
                    showCardCoverImages = showCardCoverImages,
                    onCardClick = onCardClick,
                    onCardsChanged = onCardsChanged,
                    onCardMoved = onCardMoved,
                    cardMenuActions = cardMenuActions,
                    modifier = Modifier.weight(1f)
                )
            } else {
                StaticCardsList(
                    cards = cards,
                    boardId = boardId,
                    authHeader = authHeader,
                    serverUrl = serverUrl,
                    currentUserId = currentUserId,
                    isCompactMode = isCompactMode,
                    showCardCoverImages = showCardCoverImages,
                    onCardClick = onCardClick,
                    cardMenuActions = cardMenuActions,
                    modifier = Modifier.weight(1f)
                )
            }

            // Add card button (only when not showing empty state, which has its own button)
            if (!showEmptyState) {
                Spacer(modifier = Modifier.height(8.dp))
                AddCardButton(onAddCard = onAddCard)
            }
        }
    }
}

@Composable
private fun StackHeader(
    stack: Stack,
    cardCount: Int,
    onRenameStack: () -> Unit,
    onArchiveAllCards: () -> Unit,
    onDeleteStack: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = stack.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )

            if (cardCount > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = cardCount.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }

        Box {
            IconButton(
                onClick = { showMenu = true },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = "Stack options",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false }
            ) {
                Text(
                    text = stack.title,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Rename") },
                    onClick = {
                        showMenu = false
                        onRenameStack()
                    },
                    leadingIcon = {
                        Icon(Icons.Outlined.Edit, contentDescription = null)
                    }
                )
                DropdownMenuItem(
                    text = { Text("Archive all cards") },
                    onClick = {
                        showMenu = false
                        onArchiveAllCards()
                    },
                    leadingIcon = {
                        Icon(Icons.Outlined.Archive, contentDescription = null)
                    }
                )
                DropdownMenuItem(
                    text = { Text("Delete list") },
                    onClick = {
                        showMenu = false
                        onDeleteStack()
                    },
                    leadingIcon = {
                        Icon(Icons.Outlined.Delete, contentDescription = null)
                    },
                    colors = MenuDefaults.itemColors(
                        textColor = MaterialTheme.colorScheme.error,
                        leadingIconColor = MaterialTheme.colorScheme.error
                    )
                )
            }
        }
    }
}

@Composable
private fun EmptyStackContent(
    modifier: Modifier = Modifier,
    onAddCard: () -> Unit
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Inbox,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "No cards yet",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Add your first card to get started",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onAddCard,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Card")
            }
        }
    }
}

/**
 * Cards list with compose-dnd ReorderableItem for each card.
 * Supports both reordering within the stack and moving to other stacks.
 */
@OptIn(ExperimentalDndApi::class)
@Composable
private fun DraggableCardsList(
    cards: List<Card>,
    stack: Stack,
    allCardsByStack: Map<Int, List<Card>>,
    reorderState: ReorderState<Card>,
    lazyListState: androidx.compose.foundation.lazy.LazyListState,
    boardId: Int,
    authHeader: String,
    serverUrl: String,
    currentUserId: String?,
    isCompactMode: Boolean,
    showCardCoverImages: Boolean,
    onCardClick: (Card) -> Unit,
    onCardsChanged: (Map<Int, List<Card>>) -> Unit,
    onCardMoved: ((card: Card, fromStackId: Int, toStackId: Int, newIndex: Int) -> Unit)?,
    cardMenuActions: CardMenuActions?,
    modifier: Modifier = Modifier
) {
    // Helper function to find which stack contains a card
    fun findStackIdForCard(card: Card): Int? {
        return allCardsByStack.entries.find { (_, stackCards) ->
            stackCards.any { it.id == card.id }
        }?.key
    }

    LazyColumn(
        state = lazyListState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(
            items = cards,
            key = { it.id }
        ) { card ->
            ReorderableItem(
                state = reorderState,
                key = card.id,
                data = card,
                zIndex = 1f,
                dropStrategy = DropStrategy.CenterDistance,
                onDragEnter = { state ->
                    val draggedCard = state.data
                    val fromStackId = findStackIdForCard(draggedCard)
                    val targetIndex = cards.indexOf(card)

                    if (fromStackId == null || targetIndex == -1) return@ReorderableItem

                    val newCardsByStack = allCardsByStack.toMutableMap()

                    // Remove from source
                    val sourceCards = newCardsByStack[fromStackId]?.toMutableList() ?: return@ReorderableItem
                    val removed = sourceCards.removeAll { it.id == draggedCard.id }
                    if (!removed) return@ReorderableItem
                    newCardsByStack[fromStackId] = sourceCards

                    // Add to this stack at target index
                    val targetCards = newCardsByStack[stack.id]?.toMutableList() ?: mutableListOf()
                    val safeIndex = targetIndex.coerceIn(0, targetCards.size)
                    targetCards.add(safeIndex, draggedCard)
                    newCardsByStack[stack.id] = targetCards

                    onCardsChanged(newCardsByStack)

                    // Notify about cross-stack move
                    if (fromStackId != stack.id) {
                        onCardMoved?.invoke(draggedCard, fromStackId, stack.id, safeIndex)
                    }
                },
                draggableContent = {
                    // Drag shadow content
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        shadowElevation = 8.dp,
                        tonalElevation = 4.dp
                    ) {
                        CardItem(
                            card = card,
                            authHeader = authHeader,
                            serverUrl = serverUrl,
                            currentUserId = currentUserId,
                            boardId = boardId,
                            isCompact = isCompactMode,
                            showImages = showCardCoverImages,
                            cardMenuActions = null, // No menu in drag shadow
                            onClick = { }
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                // Normal card content
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = if (isDragging) 0f else 1f
                        },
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

@Composable
private fun StaticCardsList(
    cards: List<Card>,
    boardId: Int,
    authHeader: String,
    serverUrl: String,
    currentUserId: String?,
    isCompactMode: Boolean,
    showCardCoverImages: Boolean,
    onCardClick: (Card) -> Unit,
    cardMenuActions: CardMenuActions?,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(
            items = cards,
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

@Composable
private fun AddCardButton(onAddCard: () -> Unit) {
    Button(
        onClick = onAddCard,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Icon(
            imageVector = Icons.Outlined.Add,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("Add Card")
    }
}

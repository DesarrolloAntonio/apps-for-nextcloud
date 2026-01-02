package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.stack

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardItem
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardMenuActions
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/**
 * A stack column card component that displays a stack with its header, cards list, and add button.
 * This is the iOS-style column layout used in horizontal scroll and pager layouts.
 *
 * @param stack The stack to display
 * @param boardId The board ID
 * @param authHeader Authentication header for images
 * @param serverUrl Server URL for images
 * @param currentUserId Current user ID
 * @param isCompactMode Whether to show cards in compact mode
 * @param showCardCoverImages Whether to show card cover images
 * @param isDragDropEnabled Whether drag and drop is enabled
 * @param stacksReady Whether stacks data is ready
 * @param columnWidth Fixed width for the column (null for full width)
 * @param onCardClick Callback when a card is clicked
 * @param onAddCard Callback when add card button is clicked
 * @param onCardMoved Callback when a card is moved via drag and drop
 * @param onRenameStack Callback when rename stack is selected
 * @param onArchiveAllCards Callback when archive all cards is selected
 * @param onDeleteStack Callback when delete stack is selected
 * @param cardMenuActions Card menu actions handler
 */
@Composable
fun StackColumnCard(
    stack: Stack,
    boardId: Int,
    authHeader: String,
    serverUrl: String,
    currentUserId: String? = null,
    isCompactMode: Boolean,
    showCardCoverImages: Boolean = true,
    isDragDropEnabled: Boolean = true,
    stacksReady: Boolean = true,
    columnWidth: Dp? = 300.dp,
    onCardClick: (Card) -> Unit,
    onAddCard: () -> Unit,
    onCardMoved: ((card: Card, fromStackId: Int, toStackId: Int, newIndex: Int) -> Unit)? = null,
    onRenameStack: () -> Unit,
    onArchiveAllCards: () -> Unit,
    onDeleteStack: () -> Unit,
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

    val showEmptyState = localCards.isEmpty() && stacksReady

    Surface(
        modifier = Modifier
            .then(
                if (columnWidth != null) {
                    Modifier.width(columnWidth)
                } else {
                    Modifier.fillMaxWidth()
                }
            )
            .fillMaxHeight()
            .padding(vertical = 8.dp),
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
                cardCount = localCards.size,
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
            } else if (isDragDropEnabled && onCardMoved != null) {
                DraggableCardsList(
                    cards = localCards,
                    stack = stack,
                    boardId = boardId,
                    authHeader = authHeader,
                    serverUrl = serverUrl,
                    currentUserId = currentUserId,
                    isCompactMode = isCompactMode,
                    showCardCoverImages = showCardCoverImages,
                    onCardClick = onCardClick,
                    onCardsReordered = { newCards -> localCards = newCards },
                    onPendingMove = { move -> pendingMove = move },
                    onCardMoved = onCardMoved,
                    cardMenuActions = cardMenuActions,
                    modifier = Modifier.weight(1f)
                )
            } else {
                StaticCardsList(
                    cards = localCards,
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

            Spacer(modifier = Modifier.height(8.dp))

            // Add card button
            AddCardButton(onAddCard = onAddCard)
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
                fontWeight = FontWeight.SemiBold,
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
            Text(
                text = "No cards",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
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

@Composable
private fun DraggableCardsList(
    cards: List<Card>,
    stack: Stack,
    boardId: Int,
    authHeader: String,
    serverUrl: String,
    currentUserId: String?,
    isCompactMode: Boolean,
    showCardCoverImages: Boolean,
    onCardClick: (Card) -> Unit,
    onCardsReordered: (List<Card>) -> Unit,
    onPendingMove: (Pair<Card, Int>?) -> Unit,
    onCardMoved: (card: Card, fromStackId: Int, toStackId: Int, newIndex: Int) -> Unit,
    cardMenuActions: CardMenuActions?,
    modifier: Modifier = Modifier
) {
    val lazyListState = rememberLazyListState()
    var isDraggingAny by remember { mutableStateOf(false) }

    val reorderableState = rememberReorderableLazyListState(
        lazyListState = lazyListState,
        onMove = { from, to ->
            val mutableList = cards.toMutableList()
            val movedCard = mutableList.removeAt(from.index)
            mutableList.add(to.index, movedCard)
            onCardsReordered(mutableList)
            onPendingMove(movedCard to to.index)
        }
    )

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
                state = reorderableState,
                key = card.id
            ) { isDragging ->
                LaunchedEffect(isDragging) {
                    if (isDragging && !isDraggingAny) {
                        isDraggingAny = true
                    } else if (!isDragging && isDraggingAny) {
                        isDraggingAny = false
                        // Get the pending move and trigger the callback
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

                    Box(modifier = Modifier.weight(1f)) {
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

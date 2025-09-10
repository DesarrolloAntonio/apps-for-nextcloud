package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun StackColumn(
    stack: Stack,
    isCompactMode: Boolean,
    showCardCoverImages: Boolean = true,
    isDragDropEnabled: Boolean = true,
    onCardClick: (Card) -> Unit,
    onAddCard: () -> Unit,
    onCardMoved: ((card: Card, fromStackId: Long, toStackId: Long, newIndex: Int) -> Unit)? = null
) {
    // Keep local state for cards during drag
    var localCards by remember(stack.id) { 
        mutableStateOf(stack.cards.sortedBy { it.order }) 
    }
    
    // Track the pending move to execute when drag ends
    var pendingMove by remember { mutableStateOf<Pair<Card, Int>?>(null) }
    
    // Update local cards when stack changes (this happens on error reload)
    LaunchedEffect(stack.cards) {
        localCards = stack.cards.sortedBy { it.order }
        // Clear any pending move when we get new data from server
        pendingMove = null
    }
    
    Card(
        modifier = Modifier.width(300.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 0.dp
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (isCompactMode) 8.dp else 12.dp)
        ) {
            StackHeader(
                stack = stack.copy(cards = localCards),
                isCompactMode = isCompactMode
            )

            Spacer(modifier = Modifier.height(if (isCompactMode) 4.dp else 8.dp))

            if (isDragDropEnabled && localCards.isNotEmpty()) {
                ReorderableCardsList(
                    cards = localCards,
                    stackId = stack.id,
                    isCompactMode = isCompactMode,
                    showCardCoverImages = showCardCoverImages,
                    onCardClick = onCardClick,
                    onReorder = { from, to ->
                        // Only update visual state during drag, don't call API
                        val mutableList = localCards.toMutableList()
                        val movedCard = mutableList.removeAt(from)
                        mutableList.add(to, movedCard)
                        localCards = mutableList
                        
                        // Store the move info for when drag ends
                        pendingMove = movedCard to to
                    },
                    onDragEnd = {
                        // Now that drag has ended, call the API with the final position
                        pendingMove?.let { (card, finalIndex) ->
                            println("StackColumn: Drag ended - calling API for card '${card.title}' at position $finalIndex")
                            onCardMoved?.invoke(card, stack.id, stack.id, finalIndex)
                        }
                        pendingMove = null
                    }
                )
            } else {
                SimpleCardsList(
                    cards = localCards,
                    isCompactMode = isCompactMode,
                    showCardCoverImages = showCardCoverImages,
                    onCardClick = onCardClick
                )
            }

            AddCardButton(
                isCompactMode = isCompactMode,
                onAddCard = onAddCard
            )
        }
    }
}

@Composable
private fun ReorderableCardsList(
    cards: List<Card>,
    stackId: Long,
    isCompactMode: Boolean,
    showCardCoverImages: Boolean,
    onCardClick: (Card) -> Unit,
    onReorder: (from: Int, to: Int) -> Unit,
    onDragEnd: () -> Unit
) {
    val lazyListState = rememberLazyListState()
    
    // Track if any item is being dragged
    var isDraggingAny by remember { mutableStateOf(false) }
    
    val reorderableState = rememberReorderableLazyListState(
        lazyListState = lazyListState,
        onMove = { from, to ->
            onReorder(from.index, to.index)
        }
    )
    
    LazyColumn(
        state = lazyListState,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 400.dp),
        verticalArrangement = Arrangement.spacedBy(if (isCompactMode) 4.dp else 8.dp)
    ) {
        items(
            items = cards,
            key = { it.id }
        ) { card ->
            ReorderableItem(
                state = reorderableState,
                key = card.id
            ) { isDragging ->
                // Track drag state and call onDragEnd when dragging stops
                LaunchedEffect(isDragging) {
                    if (isDragging && !isDraggingAny) {
                        isDraggingAny = true
                    } else if (!isDragging && isDraggingAny) {
                        isDraggingAny = false
                        onDragEnd()
                    }
                }
                
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .draggableHandle()
                ) {
                    CardContent(
                        card = card,
                        isCompactMode = isCompactMode,
                        showCoverImage = showCardCoverImages,
                        onClick = if (isDragging) {{ }} else {{ onCardClick(card) }}
                    )
                }
            }
        }
    }
}

@Composable
private fun SimpleCardsList(
    cards: List<Card>,
    isCompactMode: Boolean,
    showCardCoverImages: Boolean,
    onCardClick: (Card) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (isCompactMode) 4.dp else 8.dp)
    ) {
        cards.forEach { card ->
            CardContent(
                card = card,
                isCompactMode = isCompactMode,
                showCoverImage = showCardCoverImages,
                onClick = { onCardClick(card) }
            )
        }
    }
}

@Composable
private fun StackHeader(
    stack: Stack,
    isCompactMode: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = if (isCompactMode) 4.dp else 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
            )

            Spacer(modifier = Modifier.width(10.dp))

            Text(
                text = stack.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stack.cards.size.toString(),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                fontWeight = FontWeight.Normal
            )
        }
    }
}

@Composable
private fun CardContent(
    card: Card,
    isCompactMode: Boolean,
    showCoverImage: Boolean,
    onClick: () -> Unit
) {
    if (isCompactMode) {
        CompactCardItem(
            card = card,
            onClick = onClick
        )
    } else {
        NormalCardItem(
            card = card,
            showCoverImage = showCoverImage,
            onClick = onClick
        )
    }
}

@Composable
private fun NormalCardItem(
    card: Card,
    showCoverImage: Boolean,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 0.dp
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Text(
                text = card.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 20.sp
            )

            val description = card.description
            if (!description.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 2
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            CardIndicators(card = card)
        }
    }
}

@Composable
private fun AddCardButton(
    isCompactMode: Boolean,
    onAddCard: () -> Unit
) {
    TextButton(
        onClick = onAddCard,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = if (isCompactMode) 2.dp else 4.dp),
        colors = ButtonDefaults.textButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
        )
    ) {
        Icon(
            imageVector = Icons.Default.Add,
            contentDescription = null,
            modifier = Modifier.size(if (isCompactMode) 16.dp else 18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "New item",
            fontSize = if (isCompactMode) 13.sp else 14.sp,
            fontWeight = FontWeight.Normal
        )
    }
}

@Preview
@Composable
fun StackColumnPreview() {
    MaterialTheme {
        Box(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp)
        ) {
            StackColumn(
                stack = DeckPreviewData.sampleStack,
                isCompactMode = false,
                onCardClick = {},
                onAddCard = {}
            )
        }
    }
}

@Preview
@Composable
fun StackColumnCompactPreview() {
    MaterialTheme {
        Box(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp)
        ) {
            StackColumn(
                stack = DeckPreviewData.sampleStack,
                isCompactMode = true,
                onCardClick = {},
                onAddCard = {}
            )
        }
    }
}

@Preview
@Composable
fun StackColumnEmptyPreview() {
    MaterialTheme {
        Box(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp)
        ) {
            StackColumn(
                stack = DeckPreviewData.sampleStackEmpty,
                isCompactMode = false,
                onCardClick = {},
                onAddCard = {}
            )
        }
    }
}

package com.desarrollodroide.reorderable.sample.samples

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.reorderable.KanbanReorderContainer
import com.desarrollodroide.reorderable.kanbanCardItem
import com.desarrollodroide.reorderable.kanbanColumn
import com.desarrollodroide.reorderable.kanbanColumnHeader
import com.desarrollodroide.reorderable.kanbanColumnList
import com.desarrollodroide.reorderable.rememberKanbanReorderState

// --- Models ---

private data class KanbanCard(
    val id: Int,
    val title: String,
    val description: String = ""
)

private data class KanbanStack(
    val id: Int,
    val title: String,
    val color: Color,
    val cards: List<KanbanCard>
)

// --- Sample data ---

private val stackColors = listOf(
    Color(0xFF42A5F5),
    Color(0xFF66BB6A),
    Color(0xFFFF7043),
    Color(0xFFAB47BC),
    Color(0xFFEC407A),
)

private fun createSampleStacks(): List<KanbanStack> {
    val cardTitles = listOf(
        listOf("Setup project", "Create wireframes", "Define API contract", "Research competitors",
            "Write user stories", "Setup CI/CD", "Design database schema"),
        listOf("Implement login", "Build dashboard", "API integration", "Unit tests",
            "Navigation flow", "Error handling", "Profile screen", "Settings page"),
        listOf("Code review PR #42", "Fix lint warnings", "Update dependencies",
            "Test edge cases", "Performance audit"),
        listOf("Deploy staging", "QA sign-off", "Update docs", "Release notes"),
        listOf("v1.0 released", "Hotfix #1", "v1.1 released")
    )
    val stackNames = listOf("Backlog", "In Progress", "Review", "Testing", "Done")

    return stackNames.mapIndexed { index, name ->
        KanbanStack(
            id = index,
            title = name,
            color = stackColors[index],
            cards = cardTitles[index].mapIndexed { cardIndex, title ->
                KanbanCard(
                    id = index * 100 + cardIndex,
                    title = title,
                    description = "Card description for $title"
                )
            }
        )
    }
}

/**
 * Kanban Board sample following KanOne's architecture exactly:
 * - ONE KanbanReorderContainer wrapping the entire board
 * - ONE gesture handler for all columns and cards
 * - Card drag: cross-column transfer + within-column reorder
 * - Column drag: long press on header to reorder stacks
 * - Vertical auto-scroll (column) + horizontal auto-scroll (board)
 */
@Composable
fun KanbanBoardSample() {
    var stacks by remember { mutableStateOf(createSampleStacks()) }

    val boardListState = rememberLazyListState()

    val kanbanState = rememberKanbanReorderState<KanbanCard>(
        boardListState = boardListState,
        onCardReorder = { fromColumnKey, fromIndex, toColumnKey, toIndex ->
            val newStacks = stacks.toMutableList()
            val fromColumnId = fromColumnKey as Int
            val toColumnId = toColumnKey as Int

            val fromStackIdx = newStacks.indexOfFirst { it.id == fromColumnId }
            val toStackIdx = newStacks.indexOfFirst { it.id == toColumnId }
            if (fromStackIdx == -1 || toStackIdx == -1) return@rememberKanbanReorderState

            if (fromColumnId == toColumnId) {
                // Within-column reorder
                val stack = newStacks[fromStackIdx]
                val newCards = stack.cards.toMutableList().apply {
                    add(toIndex, removeAt(fromIndex))
                }
                newStacks[fromStackIdx] = stack.copy(cards = newCards)
            } else {
                // Cross-column transfer
                val fromStack = newStacks[fromStackIdx]
                val toStack = newStacks[toStackIdx]
                val card = fromStack.cards[fromIndex]
                val newFromCards = fromStack.cards.toMutableList().apply { removeAt(fromIndex) }
                val newToCards = toStack.cards.toMutableList().apply {
                    add(toIndex.coerceAtMost(size), card)
                }
                newStacks[fromStackIdx] = fromStack.copy(cards = newFromCards)
                newStacks[toStackIdx] = toStack.copy(cards = newToCards)
            }

            stacks = newStacks
        },
        onColumnReorder = { fromIndex, toIndex ->
            println("COL3 📋 onColumnReorder from=$fromIndex to=$toIndex stacksSize=${stacks.size} stackIds=${stacks.map { it.id }}")
            if (fromIndex in stacks.indices && toIndex in stacks.indices) {
                val newStacks = stacks.toMutableList().apply {
                    add(toIndex, removeAt(fromIndex))
                }
                stacks = newStacks
                println("COL3 📋 after reorder stackIds=${newStacks.map { it.id }}")
            } else {
                println("COL3 ⚠️ INVALID indices! from=$fromIndex to=$toIndex size=${stacks.size}")
            }
        }
    )

    // Find the stack color for the dragged card's current column
    val draggedCardStackColor = stacks.find { it.id == kanbanState.draggedCardColumnKey }?.color
        ?: Color.Gray

    // ONE container wrapping the entire board — like KanOne's Scaffold
    KanbanReorderContainer(
        state = kanbanState,
        modifier = Modifier.fillMaxSize(),
        cardDragOverlay = { card ->
            Card(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(
                    containerColor = draggedCardStackColor.copy(alpha = 0.9f)
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = card.title,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        columnDragOverlay = { columnKey ->
            val stack = stacks.find { it.id == columnKey }
            if (stack != null) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 4.dp,
                    shadowElevation = 8.dp
                ) {
                    Column {
                        StackHeader(
                            title = stack.title,
                            cardCount = stack.cards.size,
                            color = stack.color
                        )
                        // Show card previews in the overlay
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            stack.cards.take(5).forEach { card ->
                                KanbanCardItem(
                                    card = card,
                                    stackColor = stack.color,
                                    isDragged = false
                                )
                            }
                            if (stack.cards.size > 5) {
                                Text(
                                    text = "+${stack.cards.size - 5} more",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    ) {
        LazyRow(
            state = boardListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                count = stacks.size
            ) { stackIndex ->
                val stack = stacks[stackIndex]
                val columnListState = rememberLazyListState()
                val isColumnDragged = kanbanState.isDraggingColumn &&
                    kanbanState.draggedColumnKey == stack.id
                val ghostAlpha by animateFloatAsState(
                    targetValue = if (isColumnDragged) 0.05f else 1f,
                    animationSpec = tween(durationMillis = 150),
                    label = "columnGhostAlpha"
                )

                Surface(
                    modifier = Modifier
                        .width(280.dp)
                        .fillMaxHeight()
                        .padding(vertical = 4.dp)
                        .kanbanColumn(
                            state = kanbanState,
                            key = stack.id,
                            index = stackIndex,
                            listState = columnListState
                        )
                        .graphicsLayer {
                            alpha = ghostAlpha
                        },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 1.dp
                ) {
                    Column {
                        // Stack header — long press here drags the whole column
                        StackHeader(
                            title = stack.title,
                            cardCount = stack.cards.size,
                            color = stack.color,
                            modifier = Modifier.kanbanColumnHeader(
                                state = kanbanState,
                                columnKey = stack.id
                            )
                        )

                        // Cards LazyColumn
                        LazyColumn(
                            state = columnListState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .kanbanColumnList(
                                    state = kanbanState,
                                    columnKey = stack.id
                                ),
                            contentPadding = PaddingValues(
                                start = 8.dp, end = 8.dp,
                                top = 4.dp, bottom = 8.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(
                                items = stack.cards,
                                key = { _, card -> card.id }
                            ) { index, card ->
                                val isDragged = kanbanState.isDraggingCard &&
                                    kanbanState.draggedCardKey == card.id

                                KanbanCardItem(
                                    card = card,
                                    stackColor = stack.color,
                                    isDragged = isDragged,
                                    modifier = Modifier
                                        .kanbanCardItem(
                                            state = kanbanState,
                                            key = card.id,
                                            columnKey = stack.id,
                                            index = index,
                                            data = card
                                        )
                                        .animateItem()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StackHeader(
    title: String,
    cardCount: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = color.copy(alpha = 0.15f),
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = color,
                    modifier = Modifier.size(8.dp)
                ) {}
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = color.copy(alpha = 0.2f)
            ) {
                Text(
                    text = "$cardCount",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = color
                )
            }
        }
    }
}

@Composable
private fun KanbanCardItem(
    card: KanbanCard,
    stackColor: Color,
    isDragged: Boolean,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = if (isDragged) 0.05f else 1f
            },
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                shape = RoundedCornerShape(2.dp),
                color = stackColor.copy(alpha = 0.5f)
            ) {}

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = card.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (card.description.isNotEmpty()) {
                Text(
                    text = card.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

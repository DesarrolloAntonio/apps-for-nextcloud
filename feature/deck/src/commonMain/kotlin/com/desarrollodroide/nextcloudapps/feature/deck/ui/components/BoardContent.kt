package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.CardFilterStatus
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.DueDateFilter
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import org.jetbrains.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData

@Composable
fun BoardContent(
    board: Board,
    stacks: List<Stack>,
    isCompactMode: Boolean,
    showArchivedCards: Boolean = false,
    showCardCoverImages: Boolean = true,
    filterByTags: Set<Label> = emptySet(),
    filterByUsers: Set<Owner> = emptySet(),
    filterByStatus: CardFilterStatus = CardFilterStatus.ALL,
    filterByDueDate: DueDateFilter = DueDateFilter.ALL,
    isDragDropEnabled: Boolean = true,
    onCardClick: (Card) -> Unit,
    onAddCard: (Stack) -> Unit,
    onAddStack: () -> Unit,
    onCardMoved: ((card: Card, fromStackId: Long, toStackId: Long, newIndex: Int) -> Unit)? = null
) {
    if (stacks.isEmpty()) {
        EmptyStacksContent(onAddStack = onAddStack)
    } else {
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            val scrollState = rememberScrollState()
            
            // Filter stacks and cards
            val filteredStacks = remember(
                stacks, 
                showArchivedCards, 
                filterByTags, 
                filterByUsers, 
                filterByStatus, 
                filterByDueDate
            ) {
                stacks.map { stack ->
                    stack.copy(
                        cards = filterCards(
                            cards = stack.cards,
                            showArchived = showArchivedCards,
                            filterByTags = filterByTags,
                            filterByUsers = filterByUsers,
                            filterByStatus = filterByStatus,
                            filterByDueDate = filterByDueDate
                        )
                    )
                }
            }
            
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                filteredStacks.forEach { stack ->
                    StackColumn(
                        stack = stack,
                        boardId = board.id,
                        isCompactMode = isCompactMode,
                        showCardCoverImages = showCardCoverImages,
                        isDragDropEnabled = isDragDropEnabled,
                        onCardClick = onCardClick,
                        onAddCard = { onAddCard(stack) },
                        onCardMoved = onCardMoved
                    )
                }
                
                // Add some padding at the end for FAB
                Spacer(modifier = Modifier.width(60.dp))
            }
        }
    }
}

private fun filterCards(
    cards: List<Card>,
    showArchived: Boolean,
    filterByTags: Set<Label>,
    filterByUsers: Set<Owner>,
    filterByStatus: CardFilterStatus,
    filterByDueDate: DueDateFilter
): List<Card> {
    return cards.filter { card ->
        // Filter by archived status
        if (!showArchived && card.archived) {
            return@filter false
        }
        
        // Filter by tags
        if (filterByTags.isNotEmpty()) {
            val cardLabelIds = card.labels?.map { it.id }?.toSet() ?: emptySet()
            val filterLabelIds = filterByTags.map { it.id }.toSet()
            if (!cardLabelIds.any { it in filterLabelIds }) {
                return@filter false
            }
        }
        
        // Filter by users - check the assigned users' participant uid
        if (filterByUsers.isNotEmpty()) {
            val cardUserUids = card.assignedUsers?.map { it.participant.uid }?.toSet() ?: emptySet()
            val filterUserUids = filterByUsers.map { it.uid }.toSet()
            if (!cardUserUids.any { it in filterUserUids }) {
                return@filter false
            }
        }
        
        // Filter by status
        when (filterByStatus) {
            CardFilterStatus.ACTIVE -> {
                if (!card.done.isNullOrEmpty()) {
                    return@filter false
                }
            }
            CardFilterStatus.COMPLETED -> {
                if (card.done.isNullOrEmpty()) {
                    return@filter false
                }
            }
            CardFilterStatus.ARCHIVED -> {
                if (!card.archived) {
                    return@filter false
                }
            }
            CardFilterStatus.ALL -> {
                // No filtering needed
            }
        }
        
        // Filter by due date (duedate is String?)
        when (filterByDueDate) {
            DueDateFilter.OVERDUE -> {
                // For now, skip date filtering as it requires date parsing
                // This would need proper date parsing implementation
            }
            DueDateFilter.TODAY -> {
                // For now, skip date filtering
            }
            DueDateFilter.WEEK -> {
                // For now, skip date filtering
            }
            DueDateFilter.MONTH -> {
                // For now, skip date filtering
            }
            DueDateFilter.NO_DUE_DATE -> {
                if (!card.duedate.isNullOrEmpty()) {
                    return@filter false
                }
            }
            DueDateFilter.ALL, DueDateFilter.NO_FILTER -> {
                // No filtering needed
            }
        }
        
        true
    }
}

@Preview
@Composable
fun BoardContentPreview() {
    MaterialTheme {
        BoardContent(
            board = DeckPreviewData.sampleBoard,
            stacks = listOf(
                DeckPreviewData.sampleStack,
                DeckPreviewData.sampleStackEmpty,
                DeckPreviewData.sampleStackDone
            ),
            isCompactMode = false,
            onCardClick = {},
            onAddCard = {},
            onAddStack = {},
            onCardMoved = { _, _, _, _ -> }
        )
    }
}

@Preview
@Composable
fun BoardContentCompactModePreview() {
    MaterialTheme {
        BoardContent(
            board = DeckPreviewData.sampleBoard,
            stacks = listOf(
                DeckPreviewData.sampleStack,
                DeckPreviewData.sampleStackDone
            ),
            isCompactMode = true,
            onCardClick = {},
            onAddCard = {},
            onAddStack = {},
            onCardMoved = { _, _, _, _ -> }
        )
    }
}

@Preview
@Composable
fun BoardContentEmptyPreview() {
    MaterialTheme {
        BoardContent(
            board = DeckPreviewData.sampleBoard,
            stacks = emptyList(),
            isCompactMode = false,
            onCardClick = {},
            onAddCard = {},
            onAddStack = {},
            onCardMoved = { _, _, _, _ -> }
        )
    }
}
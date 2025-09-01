package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import org.jetbrains.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData

@Composable
fun BoardContent(
    board: Board,
    stacks: List<Stack>,
    isCompactMode: Boolean,
    onCardClick: (Card) -> Unit,
    onAddCard: (Stack) -> Unit,
    onAddStack: () -> Unit
) {
    if (stacks.isEmpty()) {
        EmptyStacksContent(onAddStack = onAddStack)
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
        ) {
            val scrollState = rememberScrollState()
            
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top // Align stacks to top
            ) {
                stacks.forEach { stack ->
                    StackColumn(
                        stack = stack,
                        isCompactMode = isCompactMode,
                        onCardClick = onCardClick,
                        onAddCard = { onAddCard(stack) }
                    )
                }
                
                // Add some padding at the end for FAB
                Spacer(modifier = Modifier.width(60.dp))
            }
        }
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
            onAddStack = {}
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
            onAddStack = {}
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
            onAddStack = {}
        )
    }
}

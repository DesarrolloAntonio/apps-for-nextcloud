package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
        Row(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            stacks.forEach { stack ->
                StackColumn(
                    stack = stack,
                    isCompactMode = isCompactMode,
                    onCardClick = onCardClick,
                    onAddCard = { onAddCard(stack) }
                )
            }

            // Add new stack button
            Card(
                modifier = Modifier
                    .width(300.dp)
                    .height(100.dp)
                    .clickable { onAddStack() },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Add list",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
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

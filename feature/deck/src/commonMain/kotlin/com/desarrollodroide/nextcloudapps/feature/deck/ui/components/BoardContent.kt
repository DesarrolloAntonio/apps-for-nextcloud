package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
                .background(MaterialTheme.colorScheme.background)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .horizontalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                stacks.forEach { stack ->
                    StackColumn(
                        stack = stack,
                        isCompactMode = isCompactMode,
                        onCardClick = onCardClick,
                        onAddCard = { onAddCard(stack) }
                    )
                }

                // Add new stack button with improved style
                Box(
                    modifier = Modifier
                        .width(280.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                        .clickable { onAddStack() }
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "New item",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp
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

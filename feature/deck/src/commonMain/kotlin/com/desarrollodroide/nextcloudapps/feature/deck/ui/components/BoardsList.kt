package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.model.deck.Board
import org.jetbrains.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData

@Composable
fun BoardsList(
    boards: List<Board>,
    onBoardClick: (Long) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Upcoming cards section
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { /* TODO: Navigate to upcoming cards */ },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarToday,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = "Upcoming cards",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        
        // Boards list
        items(
            items = boards.filter { !it.archived },
            key = { it.id }
        ) { board ->
            BoardCard(
                board = board,
                onClick = { onBoardClick(board.id) }
            )
        }
    }
}

@Preview
@Composable
fun BoardsListPreview() {
    MaterialTheme {
        BoardsList(
            boards = listOf(
                DeckPreviewData.sampleBoard,
                DeckPreviewData.sampleBoardLongTitle,
                DeckPreviewData.sampleBoardArchived
            ),
            onBoardClick = {}
        )
    }
}

@Preview
@Composable
fun BoardsListPreviewSingle() {
    MaterialTheme {
        BoardsList(
            boards = listOf(DeckPreviewData.sampleBoard),
            onBoardClick = {}
        )
    }
}

@Preview
@Composable
fun BoardsListPreviewEmpty() {
    MaterialTheme {
        BoardsList(
            boards = emptyList(),
            onBoardClick = {}
        )
    }
}

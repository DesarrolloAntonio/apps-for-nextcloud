package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.model.deck.Board
import org.jetbrains.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardsList(
    boards: List<Board>,
    onBoardClick: (Long) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFAFAFA))
    ) {
        // Upcoming cards section - more subtle
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 12.dp, bottom = 8.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable { /* TODO: Navigate to upcoming cards */ },
            shape = RoundedCornerShape(8.dp),
            color = Color(0xFFF7F6F3)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.CalendarMonth,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = Color(0xFF37352F).copy(alpha = 0.6f)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Upcoming cards",
                    fontSize = 14.sp,
                    color = Color(0xFF37352F).copy(alpha = 0.7f),
                    letterSpacing = 0.sp
                )
            }
        }
        
        // Boards list with better spacing
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = 80.dp // Space for FAB
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp) // More space between items
        ) {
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

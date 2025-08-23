package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import org.jetbrains.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData

@Composable
fun StackColumn(
    stack: Stack,
    isCompactMode: Boolean,
    onCardClick: (Card) -> Unit,
    onAddCard: () -> Unit
) {
    Card(
        modifier = Modifier
            .width(300.dp)
            .fillMaxHeight(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
        ) {
            // Stack header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stack.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = { /* TODO: Stack options */ },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "More options",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            // Cards list
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(stack.cards) { card ->
                    if (isCompactMode) {
                        CompactCardItem(
                            card = card,
                            onClick = { onCardClick(card) }
                        )
                    } else {
                        CardItem(
                            card = card,
                            onClick = { onCardClick(card) }
                        )
                    }
                }
                
                // Add card button
                item {
                    TextButton(
                        onClick = onAddCard,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add card")
                    }
                }
            }
        }
    }
}

@Preview
@Composable
fun StackColumnPreview() {
    MaterialTheme {
        Box(modifier = Modifier.height(600.dp)) {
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
        Box(modifier = Modifier.height(600.dp)) {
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
        Box(modifier = Modifier.height(400.dp)) {
            StackColumn(
                stack = DeckPreviewData.sampleStackEmpty,
                isCompactMode = false,
                onCardClick = {},
                onAddCard = {}
            )
        }
    }
}

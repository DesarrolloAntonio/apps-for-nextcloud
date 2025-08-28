package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFF8F8F8)
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 1.dp
        )
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Stack header - simplified
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = getStackColor(stack.title),
                shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = stack.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        
                        // Card count
                        if (stack.cards.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${stack.cards.size}",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }
                    }
                    
                    IconButton(
                        onClick = { /* TODO: Stack options */ },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreHoriz,
                            contentDescription = "More options",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            
            // Cards list
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(stack.cards) { card ->
                    CardItem(
                        card = card,
                        onClick = { onCardClick(card) }
                    )
                }
                
                // Add card button
                item {
                    TextButton(
                        onClick = onAddCard,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "New item",
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}

// Simplified color scheme for stacks
@Composable
private fun getStackColor(title: String): Color {
    return when (title.lowercase()) {
        "por hacer", "to do", "todo", "backlog" -> Color(0xFF00BCD4)
        "haciendo", "in progress", "doing", "working" -> Color(0xFFFF9800)
        "hecho", "done", "completed", "finished" -> Color(0xFF4CAF50)
        else -> Color(0xFF9E9E9E)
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

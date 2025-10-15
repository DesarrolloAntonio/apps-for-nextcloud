package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.model.deck.Board
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
fun BoardCard(
    board: Board,
    onClick: () -> Unit,
    onMenuClick: ((BoardMenuAction) -> Unit)? = null,
    isArchived: Boolean = false,
    hasPendingSync: Boolean = false,
    isAvailableOffline: Boolean = false
) {
    var showMenu by remember { mutableStateOf(false) }
    
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 0.dp
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Board icon with color background
            Surface(
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(12.dp),
                color = ColorUtils.parseColorString(board.color).copy(
                    alpha = if (isArchived) 0.08f else 0.15f
                )
            ) {
                Box(
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isArchived) Icons.Default.Archive else Icons.Default.Dashboard,
                        contentDescription = null,
                        tint = ColorUtils.parseColorString(board.color).copy(
                            alpha = if (isArchived) 0.6f else 1f
                        ),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            // Board info
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = board.title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isArchived) 
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        else 
                            MaterialTheme.colorScheme.onSurface
                    )
                    
                    if (isAvailableOffline) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Default.CloudDone,
                            contentDescription = "Available offline",
                            tint = Color(0xFF4CAF50),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Members info
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Group,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${board.users.size} members",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    
                    // Pending sync indicator
                    if (hasPendingSync) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Default.CloudOff,
                            contentDescription = "Not synchronized",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    
                    if (isArchived) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color(0xFFFF9800).copy(alpha = 0.15f),
                            modifier = Modifier.padding(start = 4.dp)
                        ) {
                            Text(
                                text = "Archived",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFFFF9800),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            // Menu button with dropdown
            if (onMenuClick != null) {
                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Board menu",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    BoardDropdownMenu(
                        expanded = showMenu,
                        onDismiss = { showMenu = false },
                        onMenuAction = onMenuClick,
                        isArchived = isArchived
                    )
                }
            }
        }
    }
}

@Preview
@Composable
fun BoardCardArchivedPreview() {
    MaterialTheme {
        Surface(color = Color(0xFFF3F6FF)) {
            Box(modifier = Modifier.padding(16.dp)) {
                BoardCard(
                    board = DeckPreviewData.sampleBoard,
                    onClick = {},
                    onMenuClick = {},
                    isArchived = true,
                    hasPendingSync = false
                )
            }
        }
    }
}

@Preview
@Composable
fun BoardCardPreview() {
    MaterialTheme {
        Surface(color = Color(0xFFF3F6FF)) {
            Box(modifier = Modifier.padding(16.dp)) {
                BoardCard(
                    board = DeckPreviewData.sampleBoard,
                    onClick = {},
                    onMenuClick = {},
                    hasPendingSync = false
                )
            }
        }
    }
}

@Preview
@Composable
fun BoardCardWithPendingSyncPreview() {
    MaterialTheme {
        Surface(color = Color(0xFFF3F6FF)) {
            Box(modifier = Modifier.padding(16.dp)) {
                BoardCard(
                    board = DeckPreviewData.sampleBoard,
                    onClick = {},
                    onMenuClick = {},
                    hasPendingSync = true
                )
            }
        }
    }
}

@Preview
@Composable
fun BoardCardPreviewNoMenu() {
    MaterialTheme {
        Surface(color = Color(0xFFF3F6FF)) {
            Box(modifier = Modifier.padding(16.dp)) {
                BoardCard(
                    board = DeckPreviewData.sampleBoardLongTitle,
                    onClick = {},
                    hasPendingSync = false
                )
            }
        }
    }
}

@Preview
@Composable
fun BoardCardPreviewWithUsers() {
    MaterialTheme {
        Surface(color = Color(0xFFF3F6FF)) {
            Box(modifier = Modifier.padding(16.dp)) {
                BoardCard(
                    board = DeckPreviewData.sampleBoard.copy(
                        users = listOf(
                            DeckPreviewData.sampleOwner2,
                            DeckPreviewData.sampleOwner3
                        )
                    ),
                    onClick = {},
                    onMenuClick = {},
                    hasPendingSync = false
                )
            }
        }
    }
}


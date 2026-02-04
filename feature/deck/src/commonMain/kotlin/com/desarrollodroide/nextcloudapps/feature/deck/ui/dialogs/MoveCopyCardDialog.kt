package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack

@Composable
fun MoveCopyCardDialog(
    card: Card,
    currentBoardId: Int,
    availableBoards: List<Board>,
    onDismiss: () -> Unit,
    onMoveCard: (targetBoardId: Int, targetStackId: Int) -> Unit,
    onCopyCard: (targetBoardId: Int, targetStackId: Int) -> Unit,
    onLoadBoardStacks: suspend (boardId: Int) -> List<Stack>
) {
    var selectedBoard by remember { mutableStateOf<Board?>(null) }

    // Pre-select current board when availableBoards loads
    LaunchedEffect(availableBoards) {
        if (selectedBoard == null && availableBoards.isNotEmpty()) {
            selectedBoard = availableBoards.find { it.id == currentBoardId }
        }
    }
    var selectedStack by remember { mutableStateOf<Stack?>(null) }
    var availableStacks by remember { mutableStateOf<List<Stack>>(emptyList()) }
    var expandedBoardDropdown by remember { mutableStateOf(false) }
    var expandedStackDropdown by remember { mutableStateOf(false) }
    var isLoadingStacks by remember { mutableStateOf(false) }

    // Load stacks when board is selected (including initial load for current board)
    LaunchedEffect(selectedBoard) {
        selectedBoard?.let { board ->
            isLoadingStacks = true
            availableStacks = onLoadBoardStacks(board.id)
            isLoadingStacks = false
            // Only reset stack selection when changing to a different board
            if (board.id != currentBoardId || selectedStack == null) {
                selectedStack = null
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(
                defaultElevation = 8.dp
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Move/copy card",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Board selection dropdown
                Text(
                    text = "Select a board",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedCard(
                        onClick = { expandedBoardDropdown = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "Board dropdown" },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.outlinedCardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = selectedBoard?.title ?: "Select a board",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (selectedBoard != null) {
                                    IconButton(
                                        onClick = {
                                            selectedBoard = null
                                            selectedStack = null
                                            availableStacks = emptyList()
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Clear selection",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                
                                Icon(
                                    imageVector = Icons.Outlined.ArrowDropDown,
                                    contentDescription = "Dropdown",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    DropdownMenu(
                        expanded = expandedBoardDropdown,
                        onDismissRequest = { expandedBoardDropdown = false },
                        modifier = Modifier
                            .fillMaxWidth(0.9f)
                            .heightIn(max = 200.dp)
                    ) {
                        availableBoards.forEach { board ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        // Board color indicator
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(
                                                    color = ColorUtils.parseColorString(board.color)
                                                )
                                        )
                                        
                                        Spacer(modifier = Modifier.width(12.dp))
                                        
                                        Text(
                                            text = board.title,
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    }
                                },
                                onClick = {
                                    selectedBoard = board
                                    expandedBoardDropdown = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Stack selection dropdown
                Text(
                    text = "Select a list",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedCard(
                        onClick = {
                            if (selectedBoard != null) {
                                expandedStackDropdown = true
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "Stack dropdown" },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.outlinedCardColors(
                            containerColor = if (selectedBoard != null) {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.1f)
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = selectedStack?.title ?: "Select a list",
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (selectedBoard != null) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                }
                            )
                            
                            Icon(
                                imageVector = Icons.Outlined.ArrowDropDown,
                                contentDescription = "Dropdown",
                                tint = if (selectedBoard != null) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                }
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = expandedStackDropdown,
                        onDismissRequest = { expandedStackDropdown = false },
                        modifier = Modifier
                            .fillMaxWidth(0.9f)
                            .heightIn(max = 200.dp)
                    ) {
                        availableStacks.forEach { stack ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            text = stack.title,
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        if (stack.cards.isNotEmpty()) {
                                            Text(
                                                text = "${stack.cards.size} cards",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    selectedStack = stack
                                    expandedStackDropdown = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Move button
                    OutlinedButton(
                        onClick = {
                            selectedBoard?.let { board ->
                                selectedStack?.let { stack ->
                                    onMoveCard(board.id, stack.id)
                                    onDismiss()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = selectedBoard != null && selectedStack != null,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Text(
                            text = "Move card",
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }

                    // Copy button
                    OutlinedButton(
                        onClick = {
                            selectedBoard?.let { board ->
                                selectedStack?.let { stack ->
                                    onCopyCard(board.id, stack.id)
                                    onDismiss()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = selectedBoard != null && selectedStack != null,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Text(
                            text = "Copy card",
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

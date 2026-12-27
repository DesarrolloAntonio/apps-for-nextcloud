package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperationType
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * The sheet with the changes pending upload.
 *
 * It takes the domain model [PendingSyncOperation] as is, so each row knows its `id` and can be
 * discarded. The icon is computed here, where how it is drawn matters. Same approach as on iOS,
 * see `PendingSyncSheet.swift`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PendingSyncSheet(
    isVisible: Boolean,
    pendingItems: List<PendingSyncOperation>,
    onDismiss: () -> Unit,
    onSyncAll: () -> Unit,
    onDiscardItem: (PendingSyncOperation) -> Unit = {}
) {
    if (isVisible) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            dragHandle = {
                Surface(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Box(
                        modifier = Modifier.size(width = 32.dp, height = 4.dp)
                    )
                }
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.deck_pending_sync_title_case),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = pluralStringResource(
                                R.plurals.deck_items_waiting_to_sync,
                                pendingItems.size,
                                pendingItems.size
                            ),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    
                    if (pendingItems.isNotEmpty()) {
                        Button(
                            onClick = onSyncAll,
                            modifier = Modifier.padding(start = 16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CloudUpload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.deck_sync_all))
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // Content
                if (pendingItems.isEmpty()) {
                    // Empty state
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CloudDone,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = stringResource(R.string.deck_all_synced),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.deck_no_pending_operations),
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    // List of pending items
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(pendingItems, key = { it.id }) { item ->
                            PendingSyncItemCard(
                                item = item,
                                onDiscard = { onDiscardItem(item) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingSyncItemCard(
    item: PendingSyncOperation,
    onDiscard: () -> Unit
) {
    var confirmingDiscard by remember { mutableStateOf(false) }

    if (confirmingDiscard) {
        AlertDialog(
            onDismissRequest = { confirmingDiscard = false },
            title = { Text(stringResource(R.string.deck_discard_this_change)) },
            text = {
                Text(
                    "${item.title.asString()} — ${item.description.asString()}\n\n" +
                        // What happens depends on the operation type: always saying "it is lost" would be false
                        // for edits and deletions.
                        item.type.discardConsequence.text().asString()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingDiscard = false
                        onDiscard()
                    }
                ) {
                    Text(stringResource(UiR.string.common_discard), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDiscard = false }) { Text(stringResource(UiR.string.common_cancel)) }
            }
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Icon
            Surface(
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(8.dp),
                color = getTypeColor(item.type).copy(alpha = 0.15f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = getIconForType(item.type),
                        contentDescription = null,
                        tint = getTypeColor(item.type),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            
            Spacer(modifier = Modifier.width(12.dp))
            
            // Content
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = item.title.asString(),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = item.description.asString(),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            IconButton(onClick = { confirmingDiscard = true }) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = stringResource(R.string.deck_discard_named, item.title.asString()),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun getTypeColor(type: PendingSyncOperationType): androidx.compose.ui.graphics.Color {
    return when (type) {
        PendingSyncOperationType.BOARD_CREATE -> MaterialTheme.colorScheme.primary
        PendingSyncOperationType.BOARD_UPDATE -> MaterialTheme.colorScheme.secondary
        PendingSyncOperationType.BOARD_DELETE -> MaterialTheme.colorScheme.error
        PendingSyncOperationType.STACK_CREATE -> MaterialTheme.colorScheme.primary
        PendingSyncOperationType.STACK_UPDATE -> MaterialTheme.colorScheme.secondary
        PendingSyncOperationType.STACK_DELETE -> MaterialTheme.colorScheme.error
        PendingSyncOperationType.CARD_CREATE -> MaterialTheme.colorScheme.tertiary
        PendingSyncOperationType.CARD_UPDATE -> MaterialTheme.colorScheme.secondary
        PendingSyncOperationType.CARD_DELETE -> MaterialTheme.colorScheme.error
        PendingSyncOperationType.CARD_CLONE -> MaterialTheme.colorScheme.tertiary
        PendingSyncOperationType.LABEL_CREATE -> MaterialTheme.colorScheme.tertiary
        PendingSyncOperationType.LABEL_UPDATE -> MaterialTheme.colorScheme.secondary
        PendingSyncOperationType.LABEL_DELETE -> MaterialTheme.colorScheme.error
        PendingSyncOperationType.COMMENT_CREATE -> MaterialTheme.colorScheme.tertiary
        PendingSyncOperationType.COMMENT_UPDATE -> MaterialTheme.colorScheme.secondary
        PendingSyncOperationType.COMMENT_DELETE -> MaterialTheme.colorScheme.error
        PendingSyncOperationType.USER_ASSIGN -> MaterialTheme.colorScheme.primary
        PendingSyncOperationType.USER_UNASSIGN -> MaterialTheme.colorScheme.error
        PendingSyncOperationType.LABEL_ASSIGN -> MaterialTheme.colorScheme.tertiary
        PendingSyncOperationType.LABEL_UNASSIGN -> MaterialTheme.colorScheme.error
    }
}

fun getIconForType(type: PendingSyncOperationType): ImageVector {
    return when (type) {
        PendingSyncOperationType.BOARD_CREATE -> Icons.Outlined.Add
        PendingSyncOperationType.BOARD_UPDATE -> Icons.Outlined.Edit
        PendingSyncOperationType.BOARD_DELETE -> Icons.Outlined.Delete
        PendingSyncOperationType.STACK_CREATE -> Icons.Outlined.Add
        PendingSyncOperationType.STACK_UPDATE -> Icons.Outlined.Edit
        PendingSyncOperationType.STACK_DELETE -> Icons.Outlined.Delete
        PendingSyncOperationType.CARD_CREATE -> Icons.Outlined.PostAdd
        PendingSyncOperationType.CARD_UPDATE -> Icons.Outlined.Edit
        PendingSyncOperationType.CARD_DELETE -> Icons.Outlined.Delete
        PendingSyncOperationType.CARD_CLONE -> Icons.Outlined.ContentCopy
        PendingSyncOperationType.LABEL_CREATE -> Icons.AutoMirrored.Outlined.Label
        PendingSyncOperationType.LABEL_UPDATE -> Icons.Outlined.Edit
        PendingSyncOperationType.LABEL_DELETE -> Icons.Outlined.Delete
        PendingSyncOperationType.COMMENT_CREATE -> Icons.AutoMirrored.Outlined.Comment
        PendingSyncOperationType.COMMENT_UPDATE -> Icons.Outlined.Edit
        PendingSyncOperationType.COMMENT_DELETE -> Icons.Outlined.Delete
        PendingSyncOperationType.USER_ASSIGN -> Icons.Outlined.PersonAdd
        PendingSyncOperationType.USER_UNASSIGN -> Icons.Outlined.PersonRemove
        PendingSyncOperationType.LABEL_ASSIGN -> Icons.AutoMirrored.Outlined.Label
        PendingSyncOperationType.LABEL_UNASSIGN -> Icons.Outlined.Delete
    }
}

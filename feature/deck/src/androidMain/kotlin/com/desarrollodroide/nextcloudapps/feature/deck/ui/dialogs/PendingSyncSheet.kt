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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperationType
import com.desarrollodroide.nextcloudapps.common.utils.countOf

/**
 * La hoja de cambios pendientes de subir.
 *
 * Antes recibía un `PendingSyncItem`, una copia de [PendingSyncOperation] con sólo tipo, título,
 * descripción e icono. Esa copia **tiraba el `id`**, así que la hoja no podía decir a qué operación
 * correspondía cada fila y por eso aquí no había forma de descartar nada: las filas eran adornos.
 * Había hasta un `onSyncItem` declarado que el `Card` no llegaba a usar nunca, y un
 * `BoardsListViewModel.discardPendingOperation` que no llamaba nadie.
 *
 * Ahora entra el modelo de dominio tal cual y el icono se calcula aquí (que es donde importa cómo
 * se pinta). Mismo arreglo que en iOS, ver `PendingSyncSheet.swift`.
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
                            text = "Pending Sync",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = countOf(pendingItems.size, "item") + " waiting to sync",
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
                            Text("Sync All")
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
                                text = "All synced!",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "No pending operations",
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
            title = { Text("Discard this change?") },
            text = {
                Text(
                    "${item.title} — ${item.description}\n\n" +
                        // QA-A5-03: lo que pasa depende del tipo de operación; decir siempre
                        // «se pierde» era mentira para las ediciones y para los borrados.
                        item.type.consecuenciaAlDescartar
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingDiscard = false
                        onDiscard()
                    }
                ) {
                    Text("Discard", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDiscard = false }) { Text("Cancel") }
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
                    text = item.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = item.description,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            // Descartar, VISIBLE. Aquí había una nube de "pending sync" que no hacía nada y hacía
            // creer que la fila era tocable — la queja del usuario en iOS, idéntica aquí.
            IconButton(onClick = { confirmingDiscard = true }) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "Discard ${item.title}",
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

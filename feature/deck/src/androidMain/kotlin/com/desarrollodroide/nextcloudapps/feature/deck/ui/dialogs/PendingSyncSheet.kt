package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.PostAdd
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConfirmDeleteDialog
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperationType
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What can be done with the changes that have not been uploaded. */
data class PendingSyncActions(
    val onSyncAll: () -> Unit,
    val onDiscard: (PendingSyncOperation) -> Unit
)

/**
 * The sheet with the changes pending upload.
 *
 * It takes the domain model [PendingSyncOperation] as is, so each row knows its `id` and can be
 * discarded. The icon is computed here, where how it is drawn matters. Same approach as on iOS,
 * see `PendingSyncSheet.swift`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PendingSyncSheet(items: List<PendingSyncOperation>, actions: PendingSyncActions, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = { SheetHandle() }
    ) {
        PendingSyncContent(
            items = items,
            onSyncAll = {
                actions.onSyncAll()
                onDismiss()
            },
            onDiscard = actions.onDiscard
        )
    }
}

/** Closer to the content than the one that the sheets bring. */
@Composable
internal fun SheetHandle() {
    Surface(
        modifier = Modifier.padding(vertical = 8.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
        shape = RoundedCornerShape(16.dp)
    ) {
        Box(modifier = Modifier.size(width = 32.dp, height = 4.dp))
    }
}

@Composable
private fun PendingSyncContent(
    items: List<PendingSyncOperation>,
    onSyncAll: () -> Unit,
    onDiscard: (PendingSyncOperation) -> Unit
) {
    // By its id, so that turning the device does not take the question off the screen.
    var discardingId by rememberSaveable { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp)
    ) {
        Header(items.size, onSyncAll)
        Spacer(modifier = Modifier.height(16.dp))
        if (items.isEmpty()) {
            AllSynced()
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(items, key = { it.id }) { item ->
                    PendingSyncItemCard(item, onDiscard = { discardingId = item.id })
                }
            }
        }
    }

    items.find { it.id == discardingId }?.let { item ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.deck_discard_this_change),
            text = "${item.title.asString()} — ${item.description.asString()}\n\n" +
                // What happens depends on the operation type: always saying "it is lost" would be false
                // for edits and deletions.
                item.type.discardConsequence.text().asString(),
            onDismiss = { discardingId = null },
            onConfirm = {
                discardingId = null
                onDiscard(item)
            },
            confirmText = stringResource(UiR.string.common_discard),
            icon = null
        )
    }
}

@Composable
private fun Header(count: Int, onSyncAll: () -> Unit) {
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
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = pluralStringResource(R.plurals.deck_items_waiting_to_sync, count, count),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (count > 0) {
            Button(onClick = onSyncAll, modifier = Modifier.padding(start = 16.dp)) {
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
}

@Composable
private fun AllSynced() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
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

@Composable
private fun PendingSyncItemCard(item: PendingSyncOperation, onDiscard: () -> Unit) {
    val color = getTypeColor(item.type)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(8.dp),
                color = color.copy(alpha = 0.15f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = getIconForType(item.type),
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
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
            IconButton(onClick = onDiscard) {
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
private fun getTypeColor(type: PendingSyncOperationType): Color {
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

private fun getIconForType(type: PendingSyncOperationType): ImageVector {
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

@Composable
private fun ContentPreview(items: List<PendingSyncOperation>) {
    AppTheme { Surface { PendingSyncContent(items, onSyncAll = {}, onDiscard = {}) } }
}

@ThemePreviews
@Composable
private fun PendingSyncPreview() = ContentPreview(DeckPreviewData.pendingItems)

@ThemePreviews
@Composable
private fun PendingSyncEmptyPreview() = ContentPreview(emptyList())

package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.ViewColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.reorder.ReorderContainer
import com.desarrollodroide.nextcloudapps.feature.deck.ui.reorder.rememberReorderState
import com.desarrollodroide.nextcloudapps.feature.deck.ui.reorder.reorderableItem
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** Changes the order of the lists of a board by dragging them. Nothing changes until it is saved. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReorderStacksSheet(stacks: List<Stack>, onDismiss: () -> Unit, onReorderStacks: (List<Stack>) -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = { SheetHandle() }
    ) {
        ReorderStacksContent(
            stacks = stacks,
            onSave = {
                onReorderStacks(it)
                onDismiss()
            }
        )
    }
}

@Composable
private fun ReorderStacksContent(stacks: List<Stack>, onSave: (List<Stack>) -> Unit) {
    var localStacks by remember(stacks) { mutableStateOf(stacks.sortedBy { it.order }) }
    var hasChanges by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp)
    ) {
        Header(onSave = { onSave(localStacks) }.takeIf { hasChanges })
        Spacer(modifier = Modifier.height(16.dp))
        ReorderableStacks(
            stacks = localStacks,
            onMove = { from, to ->
                localStacks = localStacks.toMutableList().apply { add(to, removeAt(from)) }
                hasChanges = true
            }
        )
    }
}

/** @param onSave null while there is nothing to save, and then there is no button. */
@Composable
private fun Header(onSave: (() -> Unit)?) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
                imageVector = Icons.Outlined.ViewColumn,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column {
                Text(
                    text = stringResource(R.string.deck_reorder_lists_title_case),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.deck_drag_to_change_order),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (onSave != null) {
            Button(onClick = onSave) { Text(stringResource(UiR.string.common_save)) }
        }
    }
}

@Composable
private fun ReorderableStacks(stacks: List<Stack>, onMove: (from: Int, to: Int) -> Unit) {
    val lazyListState = rememberLazyListState()
    val reorderState = rememberReorderState<Stack>(lazyListState = lazyListState, onReorder = onMove)

    ReorderContainer(
        state = reorderState,
        modifier = Modifier.fillMaxWidth(),
        dragOverlay = { stack ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(elevation = 8.dp, shape = RoundedCornerShape(12.dp)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(12.dp)
            ) {
                StackItemContent(stack = stack, isDragging = true)
            }
        }
    ) {
        LazyColumn(
            state = lazyListState,
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(items = stacks, key = { _, stack -> stack.id }) { index, stack ->
                val isDragged = reorderState.draggedKey == stack.id
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { alpha = if (isDragged) 0f else 1f }
                        .reorderableItem(state = reorderState, key = stack.id, index = index, data = stack)
                        .animateItem(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    StackItemContent(stack = stack, isDragging = isDragged)
                }
            }
        }
    }
}

@Composable
private fun StackItemContent(
    stack: Stack,
    isDragging: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.DragIndicator,
            contentDescription = stringResource(R.string.deck_drag_to_reorder),
            modifier = Modifier.size(24.dp),
            tint = if (isDragging) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            }
        )

        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = stack.title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = pluralStringResource(R.plurals.deck_cards, stack.cards.size, stack.cards.size),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@ThemePreviews
@Composable
private fun ReorderStacksPreview() {
    AppTheme { Surface { ReorderStacksContent(DeckPreviewData.stacks, onSave = {}) } }
}

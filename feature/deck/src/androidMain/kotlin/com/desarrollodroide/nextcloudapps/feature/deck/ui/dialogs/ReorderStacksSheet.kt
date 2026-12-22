package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.ViewColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.feature.deck.ui.reorder.ReorderContainer
import com.desarrollodroide.nextcloudapps.feature.deck.ui.reorder.reorderableItem
import com.desarrollodroide.nextcloudapps.feature.deck.ui.reorder.rememberReorderState
import com.desarrollodroide.nextcloudapps.ui.R as UiR

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReorderStacksSheet(
    isVisible: Boolean,
    stacks: List<Stack>,
    onDismiss: () -> Unit,
    onReorderStacks: (List<Stack>) -> Unit
) {
    if (isVisible) {
        var localStacks by remember(stacks) {
            mutableStateOf(stacks.sortedBy { it.order })
        }
        var hasChanges by remember { mutableStateOf(false) }

        val sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true
        )

        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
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
                    .wrapContentHeight()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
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
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.deck_drag_to_change_order),
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (hasChanges) {
                        Button(
                            onClick = {
                                onReorderStacks(localStacks)
                                onDismiss()
                            }
                        ) {
                            Text(stringResource(UiR.string.common_save))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Reorderable list
                val lazyListState = rememberLazyListState()
                val reorderState = rememberReorderState<Stack>(
                    lazyListState = lazyListState,
                    onReorder = { fromIndex, toIndex ->
                        localStacks = localStacks.toMutableList().apply {
                            add(toIndex, removeAt(fromIndex))
                        }
                        hasChanges = true
                    }
                )

                ReorderContainer(
                    state = reorderState,
                    modifier = Modifier.fillMaxWidth(),
                    dragOverlay = { stack ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(
                                    elevation = 8.dp,
                                    shape = RoundedCornerShape(12.dp)
                                ),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            StackItemContent(
                                stack = stack,
                                isDragging = true
                            )
                        }
                    }
                ) {
                    LazyColumn(
                        state = lazyListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .wrapContentHeight(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(
                            items = localStacks,
                            key = { _, stack -> stack.id }
                        ) { index, stack ->
                            val isDragged = reorderState.draggedKey == stack.id

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        alpha = if (isDragged) 0f else 1f
                                    }
                                    .reorderableItem(
                                        state = reorderState,
                                        key = stack.id,
                                        index = index,
                                        data = stack
                                    )
                                    .animateItem(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                StackItemContent(
                                    stack = stack,
                                    isDragging = isDragged
                                )
                            }
                        }
                    }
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

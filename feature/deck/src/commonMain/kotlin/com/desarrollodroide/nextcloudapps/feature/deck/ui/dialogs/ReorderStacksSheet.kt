package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.mohamedrejeb.compose.dnd.drag.DropStrategy
import com.mohamedrejeb.compose.dnd.reorder.ReorderContainer
import com.mohamedrejeb.compose.dnd.reorder.ReorderableItem
import com.mohamedrejeb.compose.dnd.reorder.rememberReorderState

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
                                text = "Reorder Lists",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Drag to change order",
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
                            Text("Save")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Reorderable list with compose-dnd
                val reorderState = rememberReorderState<Stack>()

                ReorderContainer(
                    state = reorderState,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val lazyListState = rememberLazyListState()

                    LazyColumn(
                        state = lazyListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .wrapContentHeight(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = localStacks,
                            key = { it.id }
                        ) { stack ->
                            ReorderableItem(
                                state = reorderState,
                                key = stack.id,
                                data = stack,
                                zIndex = 1f,
                                dropStrategy = DropStrategy.CenterDistance,
                                onDragEnter = { state ->
                                    val draggedStack = state.data
                                    val targetIndex = localStacks.indexOf(stack)
                                    val sourceIndex = localStacks.indexOf(draggedStack)

                                    if (sourceIndex != -1 && targetIndex != -1 && sourceIndex != targetIndex) {
                                        val mutableList = localStacks.toMutableList()
                                        val movedStack = mutableList.removeAt(sourceIndex)
                                        mutableList.add(targetIndex, movedStack)
                                        localStacks = mutableList
                                        hasChanges = true
                                    }
                                },
                                draggableContent = {
                                    // Drag shadow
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
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val elevation by animateDpAsState(
                                    targetValue = if (isDragging) 6.dp else 0.dp,
                                    animationSpec = tween(200),
                                    label = "elevation"
                                )

                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            alpha = if (isDragging) 0f else 1f
                                        }
                                        .shadow(
                                            elevation = elevation,
                                            shape = RoundedCornerShape(12.dp)
                                        ),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                                    ),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    StackItemContent(
                                        stack = stack,
                                        isDragging = isDragging
                                    )
                                }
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
            contentDescription = "Drag to reorder",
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
                text = "${stack.cards.size} cards",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

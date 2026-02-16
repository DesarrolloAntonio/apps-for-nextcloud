package com.desarrollodroide.reorderable.sample.samples

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.reorderable.ReorderContainer
import com.desarrollodroide.reorderable.reorderableItem
import com.desarrollodroide.reorderable.rememberReorderState
import kotlinx.coroutines.launch

private data class StressItem(val id: Int, val title: String)

private val stressColors = listOf(
    Color(0xFFE57373), Color(0xFF64B5F6), Color(0xFF81C784), Color(0xFFFFD54F),
    Color(0xFFBA68C8), Color(0xFFFF8A65), Color(0xFF4DB6AC), Color(0xFF7986CB),
    Color(0xFFA1887F), Color(0xFF90A4AE)
)

/**
 * Stress test: 10 columns × 100 items in LazyRow + LazyColumn.
 * Each column has its own ReorderContainer for within-column reordering.
 *
 * TODO: Cross-column drag and horizontal auto-scroll will be added
 * when CrossListReorderState is implemented.
 */
@Composable
fun StressTestSample() {
    val numColumns = 10
    val itemsPerColumn = 100

    var itemsByColumn by remember {
        mutableStateOf(
            (0 until numColumns).associate { col ->
                col to (1..itemsPerColumn).map { i ->
                    StressItem(
                        id = col * 10000 + i,
                        title = "C${col + 1}-$i"
                    )
                }
            }
        )
    }

    val lazyRowState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val totalItems = itemsByColumn.values.sumOf { it.size }

    Column(modifier = Modifier.fillMaxSize()) {
        // Stats bar
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Total: $totalItems items | $numColumns columns",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            scope.launch { lazyRowState.animateScrollToItem(0) }
                        }
                    ) { Text("⏮") }
                    FilledTonalButton(
                        onClick = {
                            scope.launch { lazyRowState.animateScrollToItem(numColumns - 1) }
                        }
                    ) { Text("⏭") }
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                repeat(5) {
                                    lazyRowState.animateScrollToItem(numColumns - 1)
                                    lazyRowState.animateScrollToItem(0)
                                }
                            }
                        }
                    ) {
                        Icon(
                            Icons.Outlined.Speed,
                            contentDescription = "Stress scroll",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Main content
        LazyRow(
            state = lazyRowState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(
                count = numColumns,
                key = { it }
            ) { columnIndex ->
                val columnItems = itemsByColumn[columnIndex] ?: emptyList()
                val color = stressColors[columnIndex % stressColors.size]
                val columnListState = rememberLazyListState()
                val columnReorderState = rememberReorderState<StressItem>(
                    lazyListState = columnListState,
                    onReorder = { from, to ->
                        val newMap = itemsByColumn.toMutableMap()
                        val newList = newMap[columnIndex]?.toMutableList()
                            ?: return@rememberReorderState
                        newList.add(to, newList.removeAt(from))
                        newMap[columnIndex] = newList
                        itemsByColumn = newMap
                    }
                )

                Surface(
                    modifier = Modifier
                        .width(240.dp)
                        .fillMaxHeight()
                        .padding(vertical = 4.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = color.copy(alpha = 0.06f)
                ) {
                    Column(modifier = Modifier.padding(6.dp)) {
                        Text(
                            text = "Col ${columnIndex + 1} (${columnItems.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(6.dp)
                        )

                        ReorderContainer(
                            state = columnReorderState,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            dragOverlay = { item ->
                                Card(
                                    modifier = Modifier.fillMaxSize(),
                                    shape = RoundedCornerShape(6.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = Color(0xFF424242)
                                    ),
                                    elevation = CardDefaults.cardElevation(
                                        defaultElevation = 12.dp
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize().padding(8.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Text(
                                            text = "✋ ${item.title}",
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        ) {
                            LazyColumn(
                                state = columnListState,
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(2.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                itemsIndexed(
                                    items = columnItems,
                                    key = { _, item -> item.id }
                                ) { index, item ->
                                    val isDraggedItem =
                                        columnReorderState.draggedKey == item.id

                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(36.dp)
                                            .graphicsLayer {
                                                alpha = if (isDraggedItem) 0.05f else 1f
                                            }
                                            .reorderableItem(
                                                state = columnReorderState,
                                                key = item.id,
                                                index = index,
                                                data = item
                                            )
                                            .animateItem(),
                                        shape = RoundedCornerShape(6.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = color.copy(alpha = 0.5f)
                                        )
                                    ) {
                                        Box(
                                            modifier = Modifier.fillMaxSize()
                                                .padding(horizontal = 8.dp),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            Text(
                                                text = item.title,
                                                color = Color.White,
                                                style = MaterialTheme.typography.bodySmall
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
    }
}

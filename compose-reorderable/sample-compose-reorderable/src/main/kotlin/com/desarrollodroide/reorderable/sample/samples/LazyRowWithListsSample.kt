package com.desarrollodroide.reorderable.sample.samples

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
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

private data class ColumnItem(val id: Int, val title: String, val column: Int)

private val columnColors = listOf(
    Color(0xFFE57373), Color(0xFF64B5F6), Color(0xFF81C784), Color(0xFFFFD54F),
    Color(0xFFBA68C8), Color(0xFFFF8A65), Color(0xFF4DB6AC), Color(0xFF7986CB)
)

/**
 * LazyRow + LazyColumn sample: 8 columns in a LazyRow, each with a
 * LazyColumn of 15 items. Each column has its own ReorderContainer
 * and ReorderState for within-column reordering.
 *
 * TODO: Cross-column drag and horizontal auto-scroll will be added
 * when CrossListReorderState is implemented.
 */
@Composable
fun LazyRowWithListsSample() {
    val numColumns = 8
    val itemsPerColumn = 15

    var itemsByColumn by remember {
        mutableStateOf(
            (0 until numColumns).associate { col ->
                col to (1..itemsPerColumn).map { i ->
                    ColumnItem(
                        id = col * 1000 + i,
                        title = "C${col + 1}-$i",
                        column = col
                    )
                }
            }
        )
    }

    val lazyRowState = rememberLazyListState()

    Box(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            state = lazyRowState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                count = numColumns,
                key = { it }
            ) { columnIndex ->
                val columnItems = itemsByColumn[columnIndex] ?: emptyList()
                val color = columnColors[columnIndex % columnColors.size]
                val columnListState = rememberLazyListState()
                val columnReorderState = rememberReorderState<ColumnItem>(
                    lazyListState = columnListState,
                    onReorder = { from, to ->
                        val newMap = itemsByColumn.toMutableMap()
                        val newList = newMap[columnIndex]?.toMutableList() ?: return@rememberReorderState
                        newList.add(to, newList.removeAt(from))
                        newMap[columnIndex] = newList
                        itemsByColumn = newMap
                    }
                )

                Surface(
                    modifier = Modifier
                        .width(280.dp)
                        .fillMaxHeight()
                        .padding(vertical = 8.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = color.copy(alpha = 0.08f),
                    tonalElevation = 1.dp
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text(
                            text = "Column ${columnIndex + 1} (${columnItems.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(8.dp)
                        )

                        ReorderContainer(
                            state = columnReorderState,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            dragOverlay = { item ->
                                Card(
                                    modifier = Modifier.fillMaxSize(),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = color.copy(alpha = 0.9f)
                                    ),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize().padding(12.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Text(
                                            text = "✋ ${item.title}",
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        ) {
                            LazyColumn(
                                state = columnListState,
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(4.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                itemsIndexed(
                                    items = columnItems,
                                    key = { _, item -> item.id }
                                ) { index, item ->
                                    val isDraggedItem = columnReorderState.draggedKey == item.id

                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp)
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
                                        shape = RoundedCornerShape(10.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = color.copy(alpha = 0.7f)
                                        )
                                    ) {
                                        Box(
                                            modifier = Modifier.fillMaxSize()
                                                .padding(horizontal = 12.dp),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            Text(
                                                text = item.title,
                                                color = Color.White,
                                                fontWeight = FontWeight.Medium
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

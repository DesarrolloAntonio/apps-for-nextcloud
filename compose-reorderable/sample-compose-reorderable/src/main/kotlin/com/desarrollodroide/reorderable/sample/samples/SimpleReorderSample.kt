package com.desarrollodroide.reorderable.sample.samples

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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

private data class SampleItem(
    val id: Int,
    val title: String,
    val color: Color,
    val height: Int // Variable height to test different sizes
)

private val sampleColors = listOf(
    Color(0xFFE57373), Color(0xFFBA68C8), Color(0xFF64B5F6),
    Color(0xFF4DB6AC), Color(0xFF81C784), Color(0xFFFFD54F),
    Color(0xFFFF8A65), Color(0xFF90A4AE), Color(0xFFA1887F),
    Color(0xFF7986CB)
)

/**
 * Simple reorder sample: Single LazyColumn with 60 items.
 * Long press to start dragging, items reorder in real-time.
 *
 * Demonstrates the core KanOne-style architecture:
 * - Gesture detection on the ReorderContainer (NOT on items)
 * - Items only report coordinates via reorderableItem modifier
 * - Auto-scroll built into the library when near edges
 * - No userScrollEnabled hack needed
 */
@Composable
fun SimpleReorderSample() {
    var items by remember {
        mutableStateOf(
            (1..60).map { i ->
                SampleItem(
                    id = i,
                    title = "Item $i",
                    color = sampleColors[i % sampleColors.size],
                    height = listOf(56, 72, 88, 64, 80)[i % 5]
                )
            }
        )
    }

    val listState = rememberLazyListState()
    val reorderState = rememberReorderState<SampleItem>(
        lazyListState = listState,
        onReorder = { fromIndex, toIndex ->
            items = items.toMutableList().apply {
                add(toIndex, removeAt(fromIndex))
            }
        }
    )

    ReorderContainer(
        state = reorderState,
        modifier = Modifier.fillMaxSize(),
        dragOverlay = { item ->
            // Floating card during drag
            Card(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = item.color.copy(alpha = 0.9f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = "✋ ${item.title}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(
                items = items,
                key = { _, item -> item.id }
            ) { index, item ->
                val isDragged = reorderState.draggedKey == item.id

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(item.height.dp)
                        .graphicsLayer {
                            // Ghost effect on original item while dragging (like KanOne)
                            alpha = if (isDragged) 0.05f else 1f
                        }
                        .reorderableItem(
                            state = reorderState,
                            key = item.id,
                            index = index,
                            data = item
                        )
                        .animateItem(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = item.color)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

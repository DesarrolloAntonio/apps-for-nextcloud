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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.desarrollodroide.reorderable.ReorderContainer
import com.desarrollodroide.reorderable.reorderableItem
import com.desarrollodroide.reorderable.rememberReorderState

private data class CrossItem(val id: Int, val title: String, val list: Int)

/**
 * Cross-list reorder sample: Two independent LazyColumn lists side by side.
 * Each list has its own ReorderState for within-list reordering.
 *
 * TODO: Cross-list drag (moving items between lists) will be added
 * when CrossListReorderState is implemented.
 */
@Composable
fun CrossListReorderSample() {
    var listA by remember {
        mutableStateOf(
            (1..30).map { CrossItem(id = it, title = "A-$it", list = 0) }
        )
    }
    var listB by remember {
        mutableStateOf(
            (31..60).map { CrossItem(id = it, title = "B-${it - 30}", list = 1) }
        )
    }

    val listStateA = rememberLazyListState()
    val stateA = rememberReorderState<CrossItem>(
        lazyListState = listStateA,
        onReorder = { from, to ->
            listA = listA.toMutableList().apply { add(to, removeAt(from)) }
        }
    )

    val listStateB = rememberLazyListState()
    val stateB = rememberReorderState<CrossItem>(
        lazyListState = listStateB,
        onReorder = { from, to ->
            listB = listB.toMutableList().apply { add(to, removeAt(from)) }
        }
    )

    Row(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // List A
        Column(modifier = Modifier.weight(1f)) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF64B5F6).copy(alpha = 0.1f),
                tonalElevation = 1.dp
            ) {
                Column {
                    Text(
                        text = "List A (${listA.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(12.dp),
                        textAlign = TextAlign.Center
                    )

                    ReorderContainer(
                        state = stateA,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        dragOverlay = { item ->
                            Card(
                                modifier = Modifier.fillMaxSize(),
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = Color(0xFF64B5F6).copy(alpha = 0.9f)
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
                            state = listStateA,
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(
                                items = listA,
                                key = { _, item -> item.id }
                            ) { index, item ->
                                val isDragged = stateA.draggedKey == item.id
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .graphicsLayer { alpha = if (isDragged) 0.05f else 1f }
                                        .reorderableItem(
                                            state = stateA,
                                            key = item.id,
                                            index = index,
                                            data = item
                                        )
                                        .animateItem(),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = Color(0xFF64B5F6).copy(alpha = 0.8f)
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize()
                                            .padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Text(
                                            text = item.title,
                                            fontWeight = FontWeight.Medium,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // List B
        Column(modifier = Modifier.weight(1f)) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF81C784).copy(alpha = 0.1f),
                tonalElevation = 1.dp
            ) {
                Column {
                    Text(
                        text = "List B (${listB.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(12.dp),
                        textAlign = TextAlign.Center
                    )

                    ReorderContainer(
                        state = stateB,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        dragOverlay = { item ->
                            Card(
                                modifier = Modifier.fillMaxSize(),
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = Color(0xFF81C784).copy(alpha = 0.9f)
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
                            state = listStateB,
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(
                                items = listB,
                                key = { _, item -> item.id }
                            ) { index, item ->
                                val isDragged = stateB.draggedKey == item.id
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .graphicsLayer { alpha = if (isDragged) 0.05f else 1f }
                                        .reorderableItem(
                                            state = stateB,
                                            key = item.id,
                                            index = index,
                                            data = item
                                        )
                                        .animateItem(),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = Color(0xFF81C784).copy(alpha = 0.8f)
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize()
                                            .padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Text(
                                            text = item.title,
                                            fontWeight = FontWeight.Medium,
                                            color = Color.White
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

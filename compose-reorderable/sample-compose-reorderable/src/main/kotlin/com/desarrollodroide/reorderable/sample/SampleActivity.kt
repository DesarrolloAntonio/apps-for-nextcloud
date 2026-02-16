package com.desarrollodroide.reorderable.sample

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.reorderable.sample.samples.CrossListReorderSample
import com.desarrollodroide.reorderable.sample.samples.KanbanBoardSample
import com.desarrollodroide.reorderable.sample.samples.LazyRowWithListsSample
import com.desarrollodroide.reorderable.sample.samples.SimpleReorderSample
import com.desarrollodroide.reorderable.sample.samples.StressTestSample

class SampleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                SampleApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SampleApp() {
    var currentSample by remember { mutableStateOf<Sample?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = currentSample?.title ?: "Compose Reorderable",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    if (currentSample != null) {
                        IconButton(onClick = { currentSample = null }) {
                            Icon(Icons.Outlined.ArrowBack, contentDescription = "Back")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            when (currentSample) {
                Sample.KanbanBoard -> KanbanBoardSample()
                Sample.SimpleReorder -> SimpleReorderSample()
                Sample.CrossList -> CrossListReorderSample()
                Sample.LazyRowWithLists -> LazyRowWithListsSample()
                Sample.StressTest -> StressTestSample()
                null -> SampleList(onSampleSelected = { currentSample = it })
            }
        }
    }
}

@Composable
private fun SampleList(onSampleSelected: (Sample) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Drag & Drop Samples",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        SampleCard(
            title = "Kanban Board (Deck)",
            description = "Stacks in LazyRow, cards in LazyColumn per stack. Like KanOne / Nextcloud Deck.",
            icon = Icons.Outlined.Dashboard,
            onClick = { onSampleSelected(Sample.KanbanBoard) }
        )

        SampleCard(
            title = "Simple Reorder",
            description = "Reorder a single LazyColumn list with 50+ items. Long press to drag.",
            icon = Icons.Outlined.SwapVert,
            onClick = { onSampleSelected(Sample.SimpleReorder) }
        )

        SampleCard(
            title = "Cross-List Reorder",
            description = "Move items between 2 LazyColumn lists side by side. 30 items per list.",
            icon = Icons.Outlined.CompareArrows,
            onClick = { onSampleSelected(Sample.CrossList) }
        )

        SampleCard(
            title = "LazyRow + LazyColumn",
            description = "8 columns in LazyRow, each with 15 items. Auto-scroll at edges. Reproduces the Deck board scenario.",
            icon = Icons.Outlined.ViewColumn,
            onClick = { onSampleSelected(Sample.LazyRowWithLists) }
        )

        SampleCard(
            title = "Stress Test",
            description = "10 columns × 100 items. Aggressive scrolling, programmatic scroll, performance monitoring.",
            icon = Icons.Outlined.Speed,
            onClick = { onSampleSelected(Sample.StressTest) }
        )
    }
}

@Composable
private fun SampleCard(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private enum class Sample(val title: String) {
    KanbanBoard("Kanban Board"),
    SimpleReorder("Simple Reorder"),
    CrossList("Cross-List Reorder"),
    LazyRowWithLists("LazyRow + Lists"),
    StressTest("Stress Test")
}

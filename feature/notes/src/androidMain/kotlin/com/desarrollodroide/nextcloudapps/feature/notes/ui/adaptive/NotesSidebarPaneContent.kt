package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.NotesSidebar
import com.desarrollodroide.nextcloudapps.feature.ui.components.GradientBackground
import com.desarrollodroide.nextcloudapps.model.notes.Note

/**
 * Sidebar pane for the notes adaptive layout.
 * Shows categories filter for tablet layout.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesSidebarPaneContent(
    categories: List<String>,
    selectedCategory: String?,
    showFavoritesOnly: Boolean,
    notes: List<Note>,
    isExpanded: Boolean,
    onAllNotesClick: () -> Unit,
    onFavoritesClick: () -> Unit,
    onCategoryClick: (String) -> Unit,
    onBackClick: (() -> Unit)? = null
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        GradientBackground()

        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Text(
                        text = "Notes",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    if (onBackClick != null) {
                        IconButton(onClick = onBackClick) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.01f)
                )
            )

            NotesSidebar(
                categories = categories,
                selectedCategory = selectedCategory,
                showFavoritesOnly = showFavoritesOnly,
                notes = notes,
                onAllNotesClick = onAllNotesClick,
                onFavoritesClick = onFavoritesClick,
                onCategoryClick = onCategoryClick,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.GradientBackground
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopFadeOverlay
import com.desarrollodroide.nextcloudapps.model.notes.Note

/**
 * Sidebar pane for the notes adaptive layout.
 * Follows the same visual pattern as BookmarksSidebarPaneContent and NewsFeedsPaneContent.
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
    val totalCount = notes.size
    val favoritesCount = notes.count { it.favorite }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        GradientBackground()

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "Notes",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    },
                    navigationIcon = {
                        if (onBackClick != null) {
                            FilledIconButton(
                                onClick = onBackClick,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = "Back"
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
                    )
                )
            }
        ) { paddingValues ->
            Box(modifier = Modifier.padding(top = paddingValues.calculateTopPadding())) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 16.dp,
                        bottom = 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Quick Access section
                    item {
                        Text(
                            text = "Quick Access",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }

                    // All Notes
                    item {
                        SidebarFilterItem(
                            icon = Icons.Default.Notes,
                            title = "All Notes",
                            isSelected = selectedCategory == null && !showFavoritesOnly,
                            onClick = onAllNotesClick,
                            count = if (totalCount > 0) totalCount else null
                        )
                    }

                    // Favorites
                    item {
                        SidebarFilterItem(
                            icon = if (showFavoritesOnly) Icons.Default.Star
                            else Icons.Outlined.StarBorder,
                            title = "Favorites",
                            isSelected = showFavoritesOnly,
                            onClick = onFavoritesClick,
                            count = if (favoritesCount > 0) favoritesCount else null
                        )
                    }

                    // Categories section
                    if (categories.isNotEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Categories",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }

                        items(categories, key = { "category_$it" }) { category ->
                            val categoryCount = notes.count { it.category == category }
                            SidebarFilterItem(
                                icon = Icons.Default.Label,
                                title = category,
                                isSelected = selectedCategory == category && !showFavoritesOnly,
                                onClick = { onCategoryClick(category) },
                                count = if (categoryCount > 0) categoryCount else null
                            )
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(32.dp))
                    }
                }

                // Fade overlay at top for visual separation from TopAppBar
                TopFadeOverlay(modifier = Modifier.align(Alignment.TopCenter))
            }
        }
    }
}

/**
 * Filter item following the same pattern as BookmarksSidebarPaneContent.
 * Uses Surface with shapes.medium and primaryContainer for selection.
 */
@Composable
private fun SidebarFilterItem(
    icon: ImageVector,
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    count: Int? = null
) {
    Surface(
        onClick = onClick,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.weight(1f)
            )

            if (count != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                    }
                ) {
                    Text(
                        text = count.toString(),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                }
            }
        }
    }
}

package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LabelOff
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppCreateFab
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.ListGroupPosition
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.connectedListItemShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.feature.ui.components.SectionLabel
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
    onNewNote: () -> Unit,
    onBackClick: (() -> Unit)? = null,
    pendingSyncCount: Int = 0,
    conflictCount: Int = 0,
    onSyncClick: () -> Unit = {},
    onConflictsClick: () -> Unit = {},
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    // Non-null on phone only → renders a "switch to Compact style" button in the top bar.
    onToggleListStyle: (() -> Unit)? = null
) {
    val totalCount = notes.size
    val favoritesCount = notes.count { it.favorite }

    // On tablet the two panes are side by side and each one blurs ITS OWN content: the bar
    // on the left came out a different tone than the one on the right and the seam between the two was
    // a straight vertical line in the middle of the header. Here the blur adds nothing anyway (the sidebar
    // has hardly any content to pass underneath), so in expanded it is turned off and both
    // headers end up the same color.
    val backdropBlur = rememberBackdropBlurState(enabled = !isExpanded)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                BackdropBlurTopBar(state = backdropBlur) {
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
                    actions = {
                        // List-style toggle (Sidebar → Compact). Phone only — the parent
                        // passes null on tablet, where the 3-pane layout always wins.
                        onToggleListStyle?.let { toggle ->
                            FilledIconButton(
                                onClick = toggle,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ViewAgenda,
                                    contentDescription = "Switch to compact view"
                                )
                            }
                        }

                        // Offline-first: global sync/conflict indicators live on the home/sidebar
                        // (always visible on tablet, uncrowded), not buried in a category's list.
                        if (pendingSyncCount > 0) {
                            BadgedBox(badge = { Badge { Text(pendingSyncCount.toString()) } }) {
                                FilledIconButton(
                                    onClick = onSyncClick,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Sync,
                                        contentDescription = "Sync pending changes"
                                    )
                                }
                            }
                        }
                        if (conflictCount > 0) {
                            BadgedBox(badge = { Badge { Text(conflictCount.toString()) } }) {
                                FilledIconButton(
                                    onClick = onConflictsClick,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = "Sync conflicts"
                                    )
                                }
                            }
                        }
                        // The sidebar has no create action, on purpose.
                        // A Notes category is not an object you create: it is born when a name is assigned to
                        // a note (see `CategoryDialog`), and the list here is derived from
                        // the notes, so an empty category is not even representable. So there
                        // is nothing to create from this pane. (In Bookmarks there is: its folders are
                        // real objects and can be empty, which is why its sidebar does carry a '+'.)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
                    )
                )
                }
            },
            floatingActionButton = {
                if (!isExpanded) {
                    AppCreateFab(contentDescription = "New note", onClick = onNewNote)
                }
            }
        ) { paddingValues ->
            val topInset = paddingValues.calculateTopPadding()
            val pullToRefreshState = rememberPullToRefreshState()
            // The sidebar is the first screen (and the only one on a phone), so it
            // needs its own pull-to-refresh. Both panes share uiState.isRefreshing,
            // so gate the spinner on whether the pull started HERE — otherwise on
            // tablet it would jump to the content pane.
            var refreshStartedHere by remember { mutableStateOf(false) }
            LaunchedEffect(isRefreshing) { if (!isRefreshing) refreshStartedHere = false }
            PullToRefreshBox(
                isRefreshing = isRefreshing && refreshStartedHere,
                onRefresh = {
                    refreshStartedHere = true
                    onRefresh()
                },
                state = pullToRefreshState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = if (backdropBlur.isSupported) 0.dp else topInset)
                    .backdropBlurSource(backdropBlur),
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = pullToRefreshState,
                        isRefreshing = isRefreshing && refreshStartedHere,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = if (backdropBlur.isSupported) topInset else 0.dp)
                    )
                }
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = if (backdropBlur.isSupported) topInset + 16.dp else 16.dp,
                        bottom = 16.dp
                    ),
                    // Tight spacing so connected-group cards visually touch.
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // Quick Access section
                    item {
                        SectionLabel("Quick Access")
                    }

                    // All Notes
                    item {
                        SidebarFilterItem(
                            icon = Icons.AutoMirrored.Filled.Notes,
                            title = "All Notes",
                            isSelected = selectedCategory == null && !showFavoritesOnly,
                            onClick = onAllNotesClick,
                            count = if (totalCount > 0) totalCount else null,
                            shape = connectedListItemShape(ListGroupPosition.Top)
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
                            count = if (favoritesCount > 0) favoritesCount else null,
                            shape = connectedListItemShape(ListGroupPosition.Bottom)
                        )
                    }

                    // Categories section (+ an "Uncategorized" row when some notes
                    // have no category — otherwise those notes are only reachable
                    // through "All Notes").
                    val uncategorizedCount = notes.count { it.category.isBlank() }
                    val showUncategorized = uncategorizedCount > 0
                    // The guard used to be `categories.isNotEmpty()`, which ate exactly the case this
                    // section exists to cover: if NO note has a category, `categories` is
                    // empty, and the "Uncategorized" row went with it, so the notes without a
                    // category were reachable only through "All Notes", which is literally what
                    // the comment above says must not happen.
                    //
                    // The code further below gives it away: `if (categories.isEmpty()) Single`
                    // inside a block that only runs when it is NOT empty. That branch was
                    // unreachable, and it is the shape the row has to have when it is alone.
                    if (categories.isNotEmpty() || showUncategorized) {
                        item {
                            Spacer(modifier = Modifier.height(16.dp))
                            SectionLabel("Categories")
                        }

                        val rowCount = categories.size + if (showUncategorized) 1 else 0
                        itemsIndexed(categories, key = { _, c -> "category_$c" }) { index, category ->
                            val position = when {
                                rowCount == 1 -> ListGroupPosition.Single
                                index == 0 -> ListGroupPosition.Top
                                index == categories.lastIndex && !showUncategorized -> ListGroupPosition.Bottom
                                else -> ListGroupPosition.Middle
                            }
                            val categoryCount = notes.count { it.category == category }
                            SidebarFilterItem(
                                icon = Icons.AutoMirrored.Filled.Label,
                                title = category,
                                isSelected = selectedCategory == category && !showFavoritesOnly,
                                onClick = { onCategoryClick(category) },
                                count = if (categoryCount > 0) categoryCount else null,
                                shape = connectedListItemShape(position)
                            )
                        }

                        if (showUncategorized) {
                            item(key = "category_uncategorized") {
                                SidebarFilterItem(
                                    icon = Icons.AutoMirrored.Filled.LabelOff,
                                    title = "Uncategorized",
                                    // "" is the uncategorized sentinel (null = all notes)
                                    isSelected = selectedCategory == "" && !showFavoritesOnly,
                                    onClick = { onCategoryClick("") },
                                    count = uncategorizedCount,
                                    shape = connectedListItemShape(
                                        if (categories.isEmpty()) ListGroupPosition.Single
                                        else ListGroupPosition.Bottom
                                    )
                                )
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(32.dp))
                    }
                }

            }
        }
    }
}

// region Previews
private val previewNotes = listOf(
    Note(1, "Monday meeting", "Review the backlog", "Work", true, 1_756_000_000L),
    Note(2, "Shopping list", "Bread, coffee, and fruit", "", false, 1_755_900_000L),
    Note(3, "App idea", "An app to manage notes", "Personal", false, 1_755_800_000L),
    Note(4, "Vacations", "Book the hotel", "Personal", true, 1_755_700_000L)
)

@Preview(name = "Sidebar - Phone", device = "spec:width=411dp,height=891dp,dpi=420")
@Composable
fun NotesSidebarPanePhonePreview() {
    MaterialTheme {
        NotesSidebarPaneContent(
            categories = listOf("Trabajo", "Personal", "Recetas"),
            selectedCategory = null,
            showFavoritesOnly = false,
            notes = previewNotes,
            isExpanded = false,
            onAllNotesClick = {},
            onFavoritesClick = {},
            onCategoryClick = {},
            onNewNote = {},
            onToggleListStyle = {}
        )
    }
}

@Preview(name = "Sidebar - Tablet", device = "spec:width=1280dp,height=800dp,dpi=240")
@Composable
fun NotesSidebarPaneTabletPreview() {
    MaterialTheme {
        NotesSidebarPaneContent(
            categories = listOf("Trabajo", "Personal", "Recetas"),
            selectedCategory = "Trabajo",
            showFavoritesOnly = false,
            notes = previewNotes,
            isExpanded = true,
            onAllNotesClick = {},
            onFavoritesClick = {},
            onCategoryClick = {},
            onNewNote = {},
            pendingSyncCount = 2,
            conflictCount = 1
        )
    }
}
// endregion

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
    count: Int? = null,
    shape: androidx.compose.ui.graphics.Shape = MaterialTheme.shapes.medium
) {
    Surface(
        onClick = onClick,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        shape = shape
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

package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import com.desarrollodroide.nextcloudapps.feature.news.ui.content.NewsListContent
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSettings
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSortOption
import com.desarrollodroide.nextcloudapps.feature.ui.components.GradientBackground
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopFadeOverlay
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder
import com.desarrollodroide.nextcloudapps.model.news.NewsItem

/**
 * Content for the articles list pane in the adaptive layout.
 * Contains the TopAppBar, filters, and NewsListContent.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsArticlesPaneContent(
    items: List<NewsItem>,
    feeds: List<NewsFeed>,
    selectedFeed: NewsFeed?,
    selectedFolder: NewsFolder?,
    selectedItem: NewsItem?,
    currentFilter: NewsFilter,
    currentSortOption: NewsSortOption,
    totalUnreadCount: Int,
    totalStarredCount: Int,
    isLoading: Boolean,
    isRefreshing: Boolean,
    settings: NewsSettings,
    isExpanded: Boolean,
    onItemClick: (NewsItem) -> Unit,
    onToggleItemRead: (Long, Boolean) -> Unit,
    onToggleItemStarred: (Long, Boolean) -> Unit,
    onShareItem: (NewsItem) -> Unit,
    onMarkAllRead: () -> Unit,
    onRefresh: () -> Unit,
    onFilterChange: (NewsFilter) -> Unit,
    onSortChange: (NewsSortOption) -> Unit,
    onBackClick: (() -> Unit)?,
    onCreateFeed: (String, Long?) -> Unit,
    folders: List<NewsFolder>
) {
    var showFilterMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showAddFeedDialog by remember { mutableStateOf(false) }

    val title = when {
        selectedFeed != null -> selectedFeed.title
        selectedFolder != null -> selectedFolder.name
        currentFilter == NewsFilter.STARRED -> "Starred"
        currentFilter == NewsFilter.UNREAD -> "Unread"
        else -> "All Articles"
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        // Background gradient
        GradientBackground()

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = title,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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
                        // Filter button
                        Box {
                            FilledIconButton(
                                onClick = { showFilterMenu = true },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FilterList,
                                    contentDescription = "Filter"
                                )
                            }
                            DropdownMenu(
                                expanded = showFilterMenu,
                                onDismissRequest = { showFilterMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("All Articles") },
                                    onClick = {
                                        onFilterChange(NewsFilter.ALL)
                                        showFilterMenu = false
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Outlined.Article, contentDescription = null)
                                    },
                                    trailingIcon = {
                                        if (currentFilter == NewsFilter.ALL) {
                                            Icon(Icons.Default.Check, contentDescription = null)
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Unread ($totalUnreadCount)") },
                                    onClick = {
                                        onFilterChange(NewsFilter.UNREAD)
                                        showFilterMenu = false
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Outlined.MarkEmailUnread, contentDescription = null)
                                    },
                                    trailingIcon = {
                                        if (currentFilter == NewsFilter.UNREAD) {
                                            Icon(Icons.Default.Check, contentDescription = null)
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Starred ($totalStarredCount)") },
                                    onClick = {
                                        onFilterChange(NewsFilter.STARRED)
                                        showFilterMenu = false
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Outlined.Star, contentDescription = null)
                                    },
                                    trailingIcon = {
                                        if (currentFilter == NewsFilter.STARRED) {
                                            Icon(Icons.Default.Check, contentDescription = null)
                                        }
                                    }
                                )
                            }
                        }

                        // Sort button
                        Box {
                            FilledIconButton(
                                onClick = { showSortMenu = true },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SwapVert,
                                    contentDescription = "Sort"
                                )
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                NewsSortOption.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option.displayName) },
                                        onClick = {
                                            onSortChange(option)
                                            showSortMenu = false
                                        },
                                        trailingIcon = {
                                            if (currentSortOption == option) {
                                                Icon(Icons.Default.Check, contentDescription = null)
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        // Mark all read
                        if (items.isNotEmpty()) {
                            FilledIconButton(
                                onClick = onMarkAllRead,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DoneAll,
                                    contentDescription = "Mark all as read"
                                )
                            }
                        }

                        // Add feed
                        FilledIconButton(
                            onClick = { showAddFeedDialog = true },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = "Add feed"
                            )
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
                NewsListContent(
                    items = items,
                    feeds = feeds,
                    currentFilter = currentFilter,
                    selectedItem = selectedItem,
                    isLoading = isLoading,
                    isRefreshing = isRefreshing,
                    settings = settings,
                    onItemClick = onItemClick,
                    onToggleItemRead = onToggleItemRead,
                    onToggleItemStarred = onToggleItemStarred,
                    onShareItem = onShareItem,
                    onRefresh = onRefresh,
                    modifier = Modifier.fillMaxSize()
                )
                // Fade overlay at top for visual separation from TopAppBar
                TopFadeOverlay(modifier = Modifier.align(Alignment.TopCenter))
            }
        }
    }

    // Add feed dialog
    if (showAddFeedDialog) {
        AddFeedDialogInArticles(
            folders = folders,
            onDismiss = { showAddFeedDialog = false },
            onConfirm = { url, folderId ->
                onCreateFeed(url, folderId)
                showAddFeedDialog = false
            }
        )
    }
}

@Composable
private fun AddFeedDialogInArticles(
    folders: List<NewsFolder>,
    onDismiss: () -> Unit,
    onConfirm: (String, Long?) -> Unit
) {
    var feedUrl by remember { mutableStateOf("") }
    var selectedFolderId by remember { mutableStateOf<Long?>(null) }
    var showFolderDropdown by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Feed") },
        text = {
            Column {
                OutlinedTextField(
                    value = feedUrl,
                    onValueChange = { feedUrl = it },
                    label = { Text("Feed URL") },
                    placeholder = { Text("https://example.com/feed.xml") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (folders.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(16.dp))

                    Box {
                        OutlinedTextField(
                            value = folders.find { it.id == selectedFolderId }?.name ?: "No folder",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Folder (optional)") },
                            trailingIcon = {
                                IconButton(onClick = { showFolderDropdown = true }) {
                                    Icon(Icons.Outlined.ArrowDropDown, contentDescription = null)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        DropdownMenu(
                            expanded = showFolderDropdown,
                            onDismissRequest = { showFolderDropdown = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("No folder") },
                                onClick = {
                                    selectedFolderId = null
                                    showFolderDropdown = false
                                }
                            )
                            folders.forEach { folder ->
                                DropdownMenuItem(
                                    text = { Text(folder.name) },
                                    onClick = {
                                        selectedFolderId = folder.id
                                        showFolderDropdown = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(feedUrl, selectedFolderId) },
                enabled = feedUrl.isNotBlank()
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

package com.desarrollodroide.nextcloudapps.feature.news.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.NewsItemCard
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiAction
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiState
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsListScreen(
    uiState: NewsUiState,
    onAction: (NewsUiAction) -> Unit,
    onItemClick: (NewsItem) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddFeedDialog by remember { mutableStateOf(false) }
    var showFilterMenu by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    val feedsMap = remember(uiState.feeds) {
        uiState.feeds.associateBy { it.id }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            Column {
                TopAppBar(
                title = {
                    Text(
                        text = when {
                            uiState.selectedFeed != null -> uiState.selectedFeed.title
                            uiState.selectedFolder != null -> uiState.selectedFolder.name
                            uiState.currentFilter == NewsFilter.STARRED -> "Starred"
                            uiState.currentFilter == NewsFilter.UNREAD -> "Unread"
                            else -> "All Articles"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (uiState.selectedFeed != null || uiState.selectedFolder != null) {
                            onAction(NewsUiAction.ClearSelection)
                        } else {
                            onBackClick()
                        }
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    // Filter button
                    Box {
                        IconButton(onClick = { showFilterMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.FilterList,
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
                                    onAction(NewsUiAction.UpdateFilter(NewsFilter.ALL))
                                    showFilterMenu = false
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Article, contentDescription = null)
                                },
                                trailingIcon = {
                                    if (uiState.currentFilter == NewsFilter.ALL) {
                                        Icon(Icons.Default.Check, contentDescription = null)
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Unread (${uiState.totalUnreadCount})") },
                                onClick = {
                                    onAction(NewsUiAction.UpdateFilter(NewsFilter.UNREAD))
                                    showFilterMenu = false
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.MarkEmailUnread, contentDescription = null)
                                },
                                trailingIcon = {
                                    if (uiState.currentFilter == NewsFilter.UNREAD) {
                                        Icon(Icons.Default.Check, contentDescription = null)
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Starred (${uiState.totalStarredCount})") },
                                onClick = {
                                    onAction(NewsUiAction.UpdateFilter(NewsFilter.STARRED))
                                    showFilterMenu = false
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Star, contentDescription = null)
                                },
                                trailingIcon = {
                                    if (uiState.currentFilter == NewsFilter.STARRED) {
                                        Icon(Icons.Default.Check, contentDescription = null)
                                    }
                                }
                            )
                        }
                    }

                    // Mark all read
                    if (uiState.items.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                val newestId = uiState.items.maxOfOrNull { it.id } ?: return@IconButton
                                onAction(NewsUiAction.MarkAllRead(newestId))
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.DoneAll,
                                contentDescription = "Mark all as read"
                            )
                        }
                    }

                    // Add feed
                    IconButton(onClick = { showAddFeedDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add feed"
                        )
                    }
                }
            )

                // Search bar
                TextField(
                    value = uiState.searchQuery,
                    onValueChange = { query ->
                        onAction(NewsUiAction.UpdateSearchQuery(query))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 8.dp),
                    placeholder = {
                        Text(
                            text = "Search articles...",
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Outlined.Search,
                            contentDescription = "Search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = {
                                onAction(NewsUiAction.UpdateSearchQuery(""))
                                focusManager.clearFocus()
                            }) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        cursorColor = MaterialTheme.colorScheme.primary
                    ),
                    shape = RoundedCornerShape(28.dp),
                    singleLine = true
                )
            }
        }
    ) { paddingValues ->
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = { onAction(NewsUiAction.Refresh) },
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when {
                uiState.isLoading && uiState.items.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                uiState.items.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = if (uiState.searchQuery.isNotEmpty()) {
                                    Icons.Outlined.Search
                                } else {
                                    Icons.Default.RssFeed
                                },
                                contentDescription = null,
                                modifier = Modifier.size(64.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = when {
                                    uiState.searchQuery.isNotEmpty() -> "No results for \"${uiState.searchQuery}\""
                                    uiState.currentFilter == NewsFilter.UNREAD -> "No unread articles"
                                    uiState.currentFilter == NewsFilter.STARRED -> "No starred articles"
                                    else -> "No articles yet"
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (uiState.feeds.isEmpty() && uiState.searchQuery.isEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Add a feed to get started",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = uiState.items,
                            key = { it.id }
                        ) { item ->
                            NewsItemCard(
                                item = item,
                                feedTitle = feedsMap[item.feedId]?.title,
                                onClick = { onItemClick(item) },
                                onStarClick = {
                                    onAction(NewsUiAction.ToggleItemStarred(item.id, item.starred))
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Error snackbar
    uiState.error?.let { error ->
        LaunchedEffect(error) {
            // Show error and clear after some time
        }
    }

    // Add feed dialog
    if (showAddFeedDialog) {
        AddFeedDialog(
            folders = uiState.folders,
            onDismiss = { showAddFeedDialog = false },
            onConfirm = { url, folderId ->
                onAction(NewsUiAction.CreateFeed(url, folderId))
                showAddFeedDialog = false
            }
        )
    }
}

@Composable
private fun AddFeedDialog(
    folders: List<com.desarrollodroide.nextcloudapps.model.news.NewsFolder>,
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
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null)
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

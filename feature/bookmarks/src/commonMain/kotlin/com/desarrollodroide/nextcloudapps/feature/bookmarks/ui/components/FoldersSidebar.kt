package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkFilter
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoldersSidebar(
    folders: List<Folder>,
    tags: List<String>,
    selectedFolder: Folder?,
    activeFilter: BookmarkFilter,
    selectedTags: Set<String>,
    tagCounts: Map<String, Int> = emptyMap(),
    totalBookmarkCount: Int = 0,
    onFolderSelected: (Folder) -> Unit,
    onFilterSelected: (BookmarkFilter) -> Unit,
    onTagToggled: (String) -> Unit,
    onCreateFolder: () -> Unit,
    onEditFolder: (Folder) -> Unit,
    onDeleteFolder: (Folder) -> Unit,
    onMoveFolder: (Folder) -> Unit,
    onRenameTag: (String) -> Unit,
    onDeleteTag: (String) -> Unit,
    onNavigateToRoot: () -> Unit,
    modifier: Modifier = Modifier
) {
    ModalDrawerSheet(
        modifier = modifier,
        drawerContainerColor = MaterialTheme.colorScheme.surface
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // Header
            item {
                Text(
                    text = "Bookmarks",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }

            // Main filters
            item {
                FilterItem(
                    icon = Icons.Default.Bookmark,
                    title = "All bookmarks",
                    isSelected = activeFilter == BookmarkFilter.ALL && selectedFolder == null,
                    onClick = onNavigateToRoot,
                    count = if (totalBookmarkCount > 0) totalBookmarkCount else null
                )
            }

            item {
                FilterItem(
                    icon = Icons.Default.AccessTime,
                    title = "Recent",
                    isSelected = activeFilter == BookmarkFilter.RECENT,
                    onClick = { onFilterSelected(BookmarkFilter.RECENT) }
                )
            }

            item {
                FilterItem(
                    icon = Icons.AutoMirrored.Filled.TrendingUp,
                    title = "Frequently clicked",
                    isSelected = activeFilter == BookmarkFilter.FREQUENTLY_CLICKED,
                    onClick = { onFilterSelected(BookmarkFilter.FREQUENTLY_CLICKED) }
                )
            }

            item {
                FilterItem(
                    icon = Icons.Default.Share,
                    title = "Shared with you",
                    isSelected = activeFilter == BookmarkFilter.SHARED_WITH_YOU,
                    onClick = { onFilterSelected(BookmarkFilter.SHARED_WITH_YOU) }
                )
            }

            item {
                FilterItem(
                    icon = Icons.Default.ContentCopy,
                    title = "Duplicated",
                    isSelected = activeFilter == BookmarkFilter.DUPLICATED,
                    onClick = { onFilterSelected(BookmarkFilter.DUPLICATED) }
                )
            }

            item {
                FilterItem(
                    icon = Icons.Default.LinkOff,
                    title = "Broken links",
                    isSelected = activeFilter == BookmarkFilter.BROKEN_LINKS,
                    onClick = { onFilterSelected(BookmarkFilter.BROKEN_LINKS) }
                )
            }

            item {
                FilterItem(
                    icon = Icons.Default.Delete,
                    title = "Trash",
                    isSelected = activeFilter == BookmarkFilter.TRASH,
                    onClick = { onFilterSelected(BookmarkFilter.TRASH) }
                )
            }

            // Folders section
            if (folders.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Folders",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                        IconButton(
                            onClick = onCreateFolder,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CreateNewFolder,
                                contentDescription = "Create folder",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                items(folders) { folder ->
                    FolderTreeItem(
                        folder = folder,
                        isSelected = selectedFolder?.id == folder.id,
                        level = 0,
                        onClick = { onFolderSelected(folder) },
                        onEdit = { onEditFolder(folder) },
                        onDelete = { onDeleteFolder(folder) },
                        onMove = { onMoveFolder(folder) },
                        onChildSelected = onFolderSelected,
                        onChildEdit = onEditFolder,
                        onChildDelete = onDeleteFolder,
                        onChildMove = onMoveFolder,
                        selectedFolderId = selectedFolder?.id
                    )
                }
            }

            // Tags section
            if (tags.isNotEmpty()) {
                item {
                    var tagSearch by remember { mutableStateOf("") }

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Tags",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )

                    if (tags.size > 5) {
                        OutlinedTextField(
                            value = tagSearch,
                            onValueChange = { tagSearch = it },
                            placeholder = {
                                Text(
                                    "Search tags...",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                )
                            },
                            trailingIcon = {
                                if (tagSearch.isNotEmpty()) {
                                    IconButton(
                                        onClick = { tagSearch = "" },
                                        modifier = Modifier.size(20.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Clear,
                                            contentDescription = "Clear",
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        )
                    }

                    val filteredTags = if (tagSearch.isBlank()) tags
                        else tags.filter { it.contains(tagSearch, ignoreCase = true) }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        filteredTags.forEach { tag ->
                            TagItem(
                                tag = tag,
                                isSelected = selectedTags.contains(tag),
                                count = tagCounts[tag],
                                onClick = { onTagToggled(tag) },
                                onRename = { onRenameTag(tag) },
                                onDelete = { onDeleteTag(tag) }
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun FilterItem(
    icon: ImageVector,
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    count: Int? = null
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable { onClick() },
        color = if (isSelected)
            MaterialTheme.colorScheme.primaryContainer
        else
            Color.Transparent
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
                modifier = Modifier.size(20.dp),
                tint = if (isSelected)
                    MaterialTheme.colorScheme.onPrimaryContainer
                else
                    MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                color = if (isSelected)
                    MaterialTheme.colorScheme.onPrimaryContainer
                else
                    MaterialTheme.colorScheme.onSurface,
                fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal
            )

            if (count != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (isSelected)
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f)
                    else
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                ) {
                    Text(
                        text = count.toString(),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected)
                            MaterialTheme.colorScheme.onPrimaryContainer
                        else
                            MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderTreeItem(
    folder: Folder,
    isSelected: Boolean,
    level: Int,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMove: () -> Unit,
    onChildSelected: (Folder) -> Unit,
    onChildEdit: (Folder) -> Unit,
    onChildDelete: (Folder) -> Unit,
    onChildMove: (Folder) -> Unit,
    selectedFolderId: Int?
) {
    var expanded by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    val hasChildren = !folder.children.isNullOrEmpty()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (level * 16).dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() },
        color = if (isSelected)
            MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
        else
            Color.Transparent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Expand/collapse button
            if (hasChildren) {
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.size(20.dp)
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandMore
                        else Icons.Default.ChevronRight,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
            } else {
                Spacer(modifier = Modifier.width(24.dp))
            }

            Icon(
                imageVector = if (expanded && hasChildren) Icons.Default.FolderOpen
                else Icons.Default.Folder,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (isSelected)
                    MaterialTheme.colorScheme.primary
                else
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = folder.title,
                modifier = Modifier.weight(1f),
                color = if (isSelected)
                    MaterialTheme.colorScheme.primary
                else
                    MaterialTheme.colorScheme.onSurface,
                fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                fontSize = 14.sp
            )

            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "More options",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        onClick = {
                            onEdit()
                            showMenu = false
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Edit, contentDescription = null)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Move") },
                        onClick = {
                            onMove()
                            showMenu = false
                        },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null)
                        }
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = {
                            Text(
                                "Delete",
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = {
                            onDelete()
                            showMenu = false
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    )
                }
            }
        }
    }

    // Render children when expanded
    AnimatedVisibility(visible = expanded && hasChildren) {
        Column {
            folder.children?.forEach { child ->
                FolderTreeItem(
                    folder = child,
                    isSelected = selectedFolderId == child.id,
                    level = level + 1,
                    onClick = { onChildSelected(child) },
                    onEdit = { onChildEdit(child) },
                    onDelete = { onChildDelete(child) },
                    onMove = { onChildMove(child) },
                    onChildSelected = onChildSelected,
                    onChildEdit = onChildEdit,
                    onChildDelete = onChildDelete,
                    onChildMove = onChildMove,
                    selectedFolderId = selectedFolderId
                )
            }
        }
    }
}

@Composable
private fun TagItem(
    tag: String,
    isSelected: Boolean,
    count: Int? = null,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() },
        color = if (isSelected)
            MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
        else
            Color.Transparent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Label,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (isSelected)
                    MaterialTheme.colorScheme.primary
                else
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = tag,
                modifier = Modifier.weight(1f),
                color = if (isSelected)
                    MaterialTheme.colorScheme.primary
                else
                    MaterialTheme.colorScheme.onSurface,
                fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                fontSize = 14.sp
            )

            if (count != null && count > 0) {
                Text(
                    text = count.toString(),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    modifier = Modifier.padding(end = 4.dp)
                )
            }

            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "More options",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        onClick = {
                            onRename()
                            showMenu = false
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Edit, contentDescription = null)
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                "Delete",
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = {
                            onDelete()
                            showMenu = false
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    )
                }
            }
        }
    }
}

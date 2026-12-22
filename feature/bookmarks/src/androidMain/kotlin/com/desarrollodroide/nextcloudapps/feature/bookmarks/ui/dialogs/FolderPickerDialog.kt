package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.ui.R as UiR

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderPickerDialog(
    title: String = stringResource(UiR.string.common_move_to_folder),
    folders: List<Folder>,
    excludeFolderId: Int? = null,
    /** Extra exclusions (e.g. the bulk-selected folders being moved — a folder can't be its own destination). */
    excludeFolderIds: Set<Int> = emptySet(),
    /** Logged-in username — folders owned by someone else (shared WITH me) are not valid destinations. */
    currentUserId: String? = null,
    /** Folders owned by others with write permission: they are valid destinations too. */
    writableSharedFolders: Set<Int> = emptySet(),
    onDismiss: () -> Unit,
    onFolderSelected: (Int) -> Unit
) {
    var currentParent by remember { mutableStateOf<Folder?>(null) }
    var navigationStack by remember { mutableStateOf(listOf<Folder>()) }

    // Owned by others **and without write permission**: with `canWrite` the server accepts the move, and the
    // web offers it as a destination.
    fun Folder.isForeign(): Boolean =
        userId != null && currentUserId != null && userId != currentUserId &&
            id !in writableSharedFolders

    val displayFolders = if (currentParent == null) {
        folders.filter { it.id != excludeFolderId && it.id !in excludeFolderIds && !it.isForeign() }
    } else {
        currentParent?.children?.filter {
            it.id != excludeFolderId && it.id !in excludeFolderIds && !it.isForeign()
        } ?: emptyList()
    }

    AlertDialog(
        // A `Dialog` opens its own composition root, so MainActivity's `testTagsAsResourceId`
        // does not reach it: without this, the test tags inside are invisible to UiAutomator even
        // though they are on screen.
        modifier = Modifier.exposeTestTags(),
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (currentParent != null) {
                    IconButton(
                        onClick = {
                            currentParent = navigationStack.lastOrNull()
                            navigationStack = if (navigationStack.isNotEmpty())
                                navigationStack.dropLast(1) else emptyList()
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(UiR.string.common_back),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = currentParent?.title ?: title,
                    fontSize = 18.sp
                )
            }
        },
        text = {
            Column {
                // Root folder option
                if (currentParent != null) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onFolderSelected(currentParent!!.id) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.bookmarks_select_this_folder),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                } else {
                    // Option to select root
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onFolderSelected(-1) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Home,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.bookmarks_root_folder),
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    if (displayFolders.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(displayFolders) { folder ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    if (!folder.children.isNullOrEmpty()) {
                                        navigationStack = if (currentParent != null) {
                                            navigationStack + currentParent!!
                                        } else {
                                            emptyList()
                                        }
                                        currentParent = folder
                                    } else {
                                        onFolderSelected(folder.id)
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = folder.title,
                                    modifier = Modifier.weight(1f)
                                )
                                if (!folder.children.isNullOrEmpty()) {
                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = stringResource(R.string.bookmarks_has_subfolders),
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                    )
                                }
                            }
                        }
                    }

                    if (displayFolders.isEmpty() && currentParent != null) {
                        item {
                            Text(
                                text = stringResource(R.string.bookmarks_no_subfolders),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                modifier = Modifier.padding(12.dp),
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(UiR.string.common_cancel))
            }
        }
    )
}

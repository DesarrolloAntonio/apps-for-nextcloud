package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material3.*
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder as BookmarkFolder
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.TagChip
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.normalizeUrl
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.parseTags
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateBookmarkDialog(
    folders: List<BookmarkFolder>,
    initialFolderId: Int? = null,
    /** Logged-in username — folders owned by someone else (shared WITH me) aren't valid create destinations. */
    currentUserId: String? = null,
    /** Folders owned by others with write permission: they are valid destinations too. */
    writableSharedFolders: Set<Int> = emptySet(),
    onDismiss: () -> Unit,
    onCreate: (url: String, title: String, description: String, tags: List<String>, folderId: Int?) -> Unit
) {
    var url by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var tagsText by rememberSaveable { mutableStateOf("") }
    var urlError by rememberSaveable { mutableStateOf(false) }
    // Selected destination folder. null = root ("No folder"), matching the iOS "Save to" picker.
    var selectedFolderId by rememberSaveable { mutableStateOf(initialFolderId) }
    var folderMenuExpanded by rememberSaveable { mutableStateOf(false) }

    // `folders` is a TREE (each folder has its `children`). Listing only the first level would leave the subfolders out
    // and, when creating from inside one, the field would say "No folder (root)".
    val foldersInList = remember(folders, currentUserId, writableSharedFolders) {
        flattenFolders(folders, currentUserId, writableSharedFolders)
    }
    // Also null when opened from a read-only folder: the bookmark goes to the root, and the field says so.
    val destination = foldersInList.firstOrNull { it.folder.id == selectedFolderId }?.folder
    
    AlertDialog(
        // A `Dialog` opens its own composition root, so MainActivity's `testTagsAsResourceId` does not reach it:
        // without `exposeTestTags`, UiAutomator does not see the test tags inside.
        //
        // `imePadding`: without it the buttons are hidden BEHIND the keyboard, and Back closes the whole
        // dialog, losing what was typed.
        modifier = Modifier
            .exposeTestTags()
            .imePadding(),
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Bookmark,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Add Bookmark") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // Height cap: without it the column grows and pushes the buttons off screen when the keyboard
                    // appears.
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        urlError = false
                    },
                    label = { Text("URL *") },
                    placeholder = { Text("example.com") },
                    isError = urlError,
                    supportingText = when {
                        urlError -> { { Text("Please enter a valid URL") } }
                        url.isNotBlank() && !Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(url.trim()) ->
                            { { Text("https:// will be added automatically") } }
                        else -> null
                    },
                    modifier = Modifier.fillMaxWidth().testTag("bm_dlg_create_bookmark_url"),
                    singleLine = true
                )
                
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    placeholder = { Text("Bookmark title") },
                    modifier = Modifier.fillMaxWidth().testTag("bm_dlg_create_bookmark_title"),
                    singleLine = true
                )
                
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    placeholder = { Text("Optional description") },
                    modifier = Modifier.fillMaxWidth().testTag("bm_dlg_create_bookmark_description"),
                    minLines = 2,
                    maxLines = 3
                )
                
                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    label = { Text("Tags") },
                    placeholder = { Text("Separate with commas") },
                    supportingText = { Text("e.g., work, important, reading") },
                    modifier = Modifier.fillMaxWidth().testTag("bm_dlg_create_bookmark_tags"),
                    singleLine = true
                )
                
                // Show tag chips
                if (tagsText.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        parseTags(tagsText, known = emptyList()).forEach { tag ->
                            TagChip(tag)
                        }
                    }
                }

                // Destination folder picker ("Save to") — matches the iOS create sheet. null = root.
                ExposedDropdownMenuBox(
                    expanded = folderMenuExpanded,
                    onExpandedChange = { folderMenuExpanded = it }
                ) {
                    OutlinedTextField(
                        value = destination?.title ?: "No folder (root)",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Save to") },
                        leadingIcon = {
                            Icon(
                                imageVector = if (destination == null) Icons.Default.FolderOff
                                else Icons.Default.Folder,
                                contentDescription = null
                            )
                        },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = folderMenuExpanded)
                        },
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = folderMenuExpanded,
                        onDismissRequest = { folderMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("No folder (root)") },
                            leadingIcon = { Icon(Icons.Default.FolderOff, contentDescription = null) },
                            onClick = {
                                selectedFolderId = null
                                folderMenuExpanded = false
                            }
                        )
                        foldersInList.forEach { (folder, depth) ->
                            DropdownMenuItem(
                                text = { Text(folder.title) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Folder,
                                        contentDescription = null,
                                        modifier = Modifier.padding(start = (depth * 12).dp)
                                    )
                                },
                                onClick = {
                                    selectedFolderId = folder.id
                                    folderMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    // Same criterion as when editing. The server rejects an invalid URL, and the
                    // bookmark would stay pending forever.
                    val normalized = normalizeUrl(url)
                    if (normalized == null) {
                        urlError = true
                    } else {
                        val tags = parseTags(tagsText, known = emptyList())
                        onCreate(
                            normalized,
                            title.ifEmpty { normalized },
                            description,
                            tags,
                            destination?.id
                        )
                    }
                }
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("bm_dlg_create_bookmark_cancel")) {
                Text("Cancel")
            }
        }
    )
}


/** A folder in the "Save to" dropdown with its depth in the tree. */
internal data class FolderInList(val folder: BookmarkFolder, val depth: Int)

/**
 * Flattens the folder tree for the dropdown, skipping folders **owned by others without write
 * permission** (in the ones shared with `canWrite` the server does allow creating, and the web offers them).
 *
 * A subfolder of a folder owned by others without permission is not offered either: if the parent
 * is not valid, neither is what is inside it.
 */
internal fun flattenFolders(
    folders: List<BookmarkFolder>,
    currentUserId: String?,
    writableSharedFolders: Set<Int>,
    depth: Int = 0
): List<FolderInList> = folders.flatMap { folder ->
    val own = folder.userId == null || folder.userId == currentUserId ||
        folder.id in writableSharedFolders
    if (!own) {
        emptyList()
    } else {
        listOf(FolderInList(folder, depth)) +
            flattenFolders(folder.children.orEmpty(), currentUserId, writableSharedFolders, depth + 1)
    }
}

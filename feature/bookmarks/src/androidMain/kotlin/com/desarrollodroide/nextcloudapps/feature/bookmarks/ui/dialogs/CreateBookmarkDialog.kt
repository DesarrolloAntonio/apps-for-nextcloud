package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.PreviewBookmarks
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.FolderInList
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.destinationsFor
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.normalizeUrl
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.parseTags
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** @param folders the ones where it can be saved. */
@Composable
internal fun CreateBookmarkDialog(
    folders: List<FolderInList>,
    initialFolderId: Int?,
    onDismiss: () -> Unit,
    onCreate: (url: String, title: String, description: String, tags: List<String>, folderId: Int?) -> Unit
) {
    var url by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var tagsText by rememberSaveable { mutableStateOf("") }
    var urlError by rememberSaveable { mutableStateOf(false) }
    // Null = root ("No folder"), matching the iOS "Save to" picker.
    var selectedFolderId by rememberSaveable { mutableStateOf(initialFolderId) }
    // Also null when opened from a read-only folder: the bookmark goes to the root, and the field says so.
    val destination = folders.firstOrNull { it.folder.id == selectedFolderId }?.folder

    val onAdd = {
        // Same criterion as when editing. The server rejects an invalid URL, and the bookmark would stay pending
        // forever.
        val normalized = normalizeUrl(url)
        if (normalized == null) {
            urlError = true
        } else {
            val tags = parseTags(tagsText, known = emptyList())
            onCreate(normalized, title.ifEmpty { normalized }, description, tags, destination?.id)
        }
    }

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
        title = { Text(stringResource(R.string.bookmarks_add_bookmark)) },
        text = {
            BookmarkForm {
                NewUrlField(
                    value = url,
                    onValueChange = {
                        url = it
                        urlError = false
                    },
                    isError = urlError
                )
                BookmarkTitleField(title, { title = it }, testTag = "bm_dlg_create_bookmark_title")
                BookmarkDescriptionField(
                    value = description,
                    onValueChange = { description = it },
                    testTag = "bm_dlg_create_bookmark_description"
                )
                BookmarkTagsField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    known = emptyList(),
                    testTag = "bm_dlg_create_bookmark_tags"
                )
                SaveToField(folders, destination, onSelected = { selectedFolderId = it })
            }
        },
        confirmButton = {
            TextButton(onClick = onAdd) { Text(stringResource(UiR.string.common_add)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("bm_dlg_create_bookmark_cancel")) {
                Text(stringResource(UiR.string.common_cancel))
            }
        }
    )
}

@Composable
private fun NewUrlField(value: String, onValueChange: (String) -> Unit, isError: Boolean) {
    val help = when {
        isError -> R.string.bookmarks_please_enter_a_valid_url
        value.isNotBlank() && !SCHEME.containsMatchIn(value.trim()) ->
            R.string.bookmarks_https_will_be_added_automatically
        else -> null
    }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(R.string.bookmarks_url)) },
        placeholder = { Text("example.com") },
        isError = isError,
        supportingText = help?.let { { Text(stringResource(it)) } },
        modifier = Modifier.fillMaxWidth().testTag("bm_dlg_create_bookmark_url"),
        singleLine = true
    )
}

private val SCHEME = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://")

/** The folder it is saved in, as in the iOS sheet. Null is the root. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SaveToField(folders: List<FolderInList>, destination: Folder?, onSelected: (Int?) -> Unit) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = isOpen, onExpandedChange = { isOpen = it }) {
        OutlinedTextField(
            value = destination?.title ?: stringResource(R.string.bookmarks_no_folder_root),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.bookmarks_save_to)) },
            leadingIcon = {
                Icon(
                    imageVector = if (destination == null) Icons.Default.FolderOff else Icons.Default.Folder,
                    contentDescription = null
                )
            },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = isOpen) },
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.bookmarks_no_folder_root)) },
                leadingIcon = { Icon(Icons.Default.FolderOff, contentDescription = null) },
                onClick = {
                    onSelected(null)
                    isOpen = false
                }
            )
            folders.forEach { (folder, depth) ->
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
                        onSelected(folder.id)
                        isOpen = false
                    }
                )
            }
        }
    }
}

@ThemePreviews
@Composable
private fun CreateBookmarkDialogPreview() {
    AppTheme {
        CreateBookmarkDialog(
            folders = PreviewBookmarks.folders.destinationsFor(userId = null, writableShared = emptySet()),
            initialFolderId = 3,
            onDismiss = {},
            onCreate = { _, _, _, _, _ -> }
        )
    }
}

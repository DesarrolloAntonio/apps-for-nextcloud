package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.previewNews
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder
import com.desarrollodroide.nextcloudapps.news.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What can be asked on top of the list of feeds. */
internal enum class NewsFeedsDialog {
    NEW_FEED, RENAME_FEED, MOVE_FEED, DELETE_FEED,
    NEW_FOLDER, RENAME_FOLDER, DELETE_FOLDER
}

/**
 * The open [dialog] of the list of feeds.
 *
 * @param targetId the feed or the folder that it is about. If it is no longer there, neither is the dialog.
 * @param folders all of them: with "Hide empty folders" on, a new one is not in the list, and there would be no way to
 *   put the first feed in it.
 */
@Composable
internal fun NewsFeedsDialogs(
    dialog: NewsFeedsDialog,
    targetId: Long?,
    feeds: List<NewsFeed>,
    folders: List<NewsFolder>,
    actions: NewsSubscriptionActions,
    onDismiss: () -> Unit
) {
    val feed = feeds.find { it.id == targetId }
    val folder = folders.find { it.id == targetId }
    when (dialog) {
        NewsFeedsDialog.NEW_FEED -> NewFeedDialog(
            folders = folders,
            onDismiss = onDismiss,
            onConfirm = { url, folderId ->
                actions.onCreateFeed(url, folderId)
                onDismiss()
            }
        )
        // The title belongs to the client: the server keeps whatever is set and does not overwrite it with the RSS one.
        NewsFeedsDialog.RENAME_FEED -> feed?.let {
            TextDialog(
                title = stringResource(R.string.news_rename_feed),
                label = stringResource(R.string.news_feed_name),
                confirmText = stringResource(UiR.string.common_save),
                initialText = it.title,
                onDismiss = onDismiss,
                onConfirm = { title ->
                    actions.onRenameFeed(it.id, title.trim())
                    onDismiss()
                }
            )
        }
        NewsFeedsDialog.MOVE_FEED -> feed?.let {
            MoveFeedDialog(
                feed = it,
                folders = folders,
                onDismiss = onDismiss,
                onConfirm = { folderId ->
                    actions.onMoveFeed(it.id, folderId)
                    onDismiss()
                }
            )
        }
        NewsFeedsDialog.DELETE_FEED -> feed?.let {
            DeleteDialog(
                title = stringResource(R.string.news_unsubscribe_question),
                text = stringResource(R.string.news_and_its_articles_will_be_removed_from_the, it.title),
                confirmText = stringResource(R.string.news_unsubscribe),
                onDismiss = onDismiss,
                onConfirm = {
                    actions.onDeleteFeed(it.id)
                    onDismiss()
                }
            )
        }
        NewsFeedsDialog.NEW_FOLDER -> TextDialog(
            title = stringResource(R.string.news_add_folder),
            label = stringResource(R.string.news_folder_name),
            confirmText = stringResource(UiR.string.common_add),
            onDismiss = onDismiss,
            onConfirm = { name ->
                actions.onCreateFolder(name)
                onDismiss()
            }
        )
        NewsFeedsDialog.RENAME_FOLDER -> folder?.let {
            TextDialog(
                title = stringResource(R.string.news_rename_folder),
                label = stringResource(UiR.string.common_folder_name),
                confirmText = stringResource(UiR.string.common_save),
                initialText = it.name,
                onDismiss = onDismiss,
                onConfirm = { name ->
                    actions.onRenameFolder(it.id, name.trim())
                    onDismiss()
                }
            )
        }
        NewsFeedsDialog.DELETE_FOLDER -> folder?.let {
            DeleteDialog(
                title = stringResource(R.string.news_delete_folder),
                text = stringResource(R.string.news_will_be_removed_its_feeds_are_kept_outside, it.name),
                confirmText = stringResource(UiR.string.common_delete),
                onDismiss = onDismiss,
                onConfirm = {
                    actions.onDeleteFolder(it.id)
                    onDismiss()
                }
            )
        }
    }
}

/** Asks for a name. There is nothing to confirm while it is blank or, when renaming, while it has not changed. */
@Composable
private fun TextDialog(
    title: String,
    label: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    initialText: String = ""
) {
    var text by rememberSaveable { mutableStateOf(initialText) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank() && text.trim() != initialText) {
                Text(confirmText)
            }
        },
        dismissButton = { CancelButton(onDismiss) }
    )
}

@Composable
private fun DeleteDialog(
    title: String,
    text: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmText, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { CancelButton(onDismiss) }
    )
}

@Composable
private fun NewFeedDialog(folders: List<NewsFolder>, onDismiss: () -> Unit, onConfirm: (String, Long?) -> Unit) {
    var url by rememberSaveable { mutableStateOf("") }
    var folderId by rememberSaveable { mutableStateOf<Long?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.news_add_feed)) },
        text = {
            Column {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.news_feed_url)) },
                    placeholder = { Text("https://example.com/feed.xml") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (folders.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    FolderField(folders, folderId, onSelect = { folderId = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(url, folderId) }, enabled = url.isNotBlank()) {
                Text(stringResource(UiR.string.common_add))
            }
        },
        dismissButton = { CancelButton(onDismiss) }
    )
}

/** The folder of a new feed, which can be none. */
@Composable
private fun FolderField(folders: List<NewsFolder>, selectedId: Long?, onSelect: (Long?) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    val noFolder = stringResource(UiR.string.common_no_folder)
    Box {
        OutlinedTextField(
            value = folders.find { it.id == selectedId }?.name ?: noFolder,
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.news_folder_optional)) },
            trailingIcon = {
                IconButton(onClick = { isOpen = true }) {
                    Icon(Icons.Outlined.ArrowDropDown, contentDescription = null)
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            FolderOptions(folders, noFolder) { id, name ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = {
                        onSelect(id)
                        isOpen = false
                    }
                )
            }
        }
    }
}

@Composable
private fun MoveFeedDialog(
    feed: NewsFeed,
    folders: List<NewsFolder>,
    onDismiss: () -> Unit,
    onConfirm: (Long?) -> Unit
) {
    // `folderId == 0L` is the root in the News API; it is shown as "No folder".
    val currentFolderId = feed.folderId?.takeIf { it != 0L }
    var selectedId by rememberSaveable { mutableStateOf(currentFolderId) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.news_move_feed)) },
        text = {
            Column {
                Text(
                    text = feed.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(12.dp))
                // With no folders the only option would be the one it already has, so just say so.
                if (folders.isEmpty()) {
                    Text(stringResource(R.string.news_you_dont_have_any_folders_yet_create_one))
                } else {
                    Column(modifier = Modifier.selectableGroup()) {
                        FolderOptions(folders, stringResource(UiR.string.common_no_folder)) { id, name ->
                            FolderRadio(name, isSelected = id == selectedId, onClick = { selectedId = id })
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(selectedId) },
                enabled = folders.isNotEmpty() && selectedId != currentFolderId
            ) {
                Text(stringResource(UiR.string.common_move))
            }
        },
        dismissButton = { CancelButton(onDismiss) }
    )
}

/** Where a feed can be: outside any folder, which has no id and goes first, or in one of [folders]. */
@Composable
private fun FolderOptions(
    folders: List<NewsFolder>,
    noFolder: String,
    option: @Composable (id: Long?, name: String) -> Unit
) {
    option(null, noFolder)
    folders.forEach { option(it.id, it.name) }
}

@Composable
private fun FolderRadio(name: String, isSelected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = isSelected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = isSelected, onClick = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CancelButton(onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(stringResource(UiR.string.common_cancel)) }
}

@ThemePreviews
@Composable
private fun NewFeedDialogPreview() {
    AppTheme { NewFeedDialog(previewNews.folders, onDismiss = {}, onConfirm = { _, _ -> }) }
}

@ThemePreviews
@Composable
private fun MoveFeedDialogPreview() {
    AppTheme { MoveFeedDialog(previewNews.feeds.first(), previewNews.folders, onDismiss = {}, onConfirm = {}) }
}

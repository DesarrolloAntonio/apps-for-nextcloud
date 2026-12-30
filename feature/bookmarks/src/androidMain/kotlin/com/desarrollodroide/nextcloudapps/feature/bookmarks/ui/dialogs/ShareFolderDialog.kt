package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.PreviewBookmarks
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.model.bookmarks.Share
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What can be done with the shares of a folder. */
data class ShareFolderActions(
    val onShareWith: (username: String, canWrite: Boolean, canShare: Boolean) -> Unit,
    val onPermissionsChange: (shareId: Int, canWrite: Boolean, canShare: Boolean) -> Unit,
    val onRemove: (shareId: Int) -> Unit,
    /** Creates the public link, or deletes it. */
    val onPublicLinkToggle: () -> Unit,
    val onCopyPublicLink: (String) -> Unit
)

/** Who [folder] is shared with, and its public link. */
@Composable
internal fun ShareFolderDialog(
    folder: Folder,
    state: BookmarksUiState,
    actions: ShareFolderActions,
    onDismiss: () -> Unit
) {
    var username by rememberSaveable { mutableStateOf("") }
    var canWrite by rememberSaveable { mutableStateOf(false) }
    var canShare by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        // A `Dialog` opens its own composition root, so MainActivity's `testTagsAsResourceId` does not reach it:
        // without `exposeTestTags`, UiAutomator does not see the test tags inside.
        //
        // `imePadding` and a scrollable content, both needed: with the keyboard open, without the first the dialog is
        // covered, and without the second the content is squashed and the list of shares cannot be reached.
        modifier = Modifier
            .exposeTestTags()
            .imePadding(),
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Share,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(stringResource(R.string.bookmarks_share, folder.title)) },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    UsernameField(
                        value = username,
                        onValueChange = { username = it },
                        onAdd = {
                            actions.onShareWith(username, canWrite, canShare)
                            username = ""
                            canWrite = false
                            canShare = false
                        }
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Permission(stringResource(UiR.string.common_can_edit), canWrite, { canWrite = it })
                        Permission(stringResource(UiR.string.common_can_share), canShare, { canShare = it })
                    }
                }

                item { HorizontalDivider() }
                item { PublicLink(state.folderPublicLink, actions) }

                if (state.isLoadingShares) item { LoadingShares() }

                // Items of this list and not a nested LazyColumn.
                if (state.folderShares.isNotEmpty()) {
                    item { HorizontalDivider() }
                    item {
                        Text(
                            text = stringResource(R.string.bookmarks_shared_with),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    items(state.folderShares, key = { it.id }) { ShareRow(it, actions) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_close)) }
        }
    )
}

@Composable
private fun UsernameField(value: String, onValueChange: (String) -> Unit, onAdd: () -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(R.string.bookmarks_username_or_group)) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        trailingIcon = {
            if (value.isNotBlank()) {
                IconButton(onClick = onAdd) {
                    Icon(
                        imageVector = Icons.Default.PersonAdd,
                        contentDescription = stringResource(R.string.bookmarks_add_share)
                    )
                }
            }
        }
    )
}

@Composable
private fun Permission(name: String, isGiven: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = isGiven, onCheckedChange = onChange)
        Text(name, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun PublicLink(link: String?, actions: ShareFolderActions) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Default.Link,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = if (link != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.bookmarks_public_link),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        if (link != null) {
            IconButton(onClick = { actions.onCopyPublicLink(link) }, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = stringResource(R.string.bookmarks_copy_link),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Switch(checked = link != null, onCheckedChange = { actions.onPublicLinkToggle() })
    }
}

@Composable
private fun LoadingShares() {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun ShareRow(share: Share, actions: ShareFolderActions) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (share.type == 0) Icons.Default.Person else Icons.Default.Group,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = share.participant,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = { actions.onPermissionsChange(share.id, !share.canWrite, share.canShare) },
            modifier = Modifier.size(28.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = stringResource(
                    if (share.canWrite) UiR.string.common_can_edit else R.string.bookmarks_read_only
                ),
                modifier = Modifier.size(16.dp),
                tint = if (share.canWrite) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                }
            )
        }
        IconButton(onClick = { actions.onRemove(share.id) }, modifier = Modifier.size(28.dp)) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.bookmarks_remove_share),
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.error
            )
        }
    }
}

@ThemePreviews
@Composable
private fun ShareFolderDialogPreview() {
    AppTheme {
        ShareFolderDialog(
            folder = PreviewBookmarks.folders.first(),
            state = BookmarksUiState(
                folderShares = listOf(
                    Share(id = 1, folderId = 1, participant = "alice", type = 0, canWrite = true, canShare = false),
                    Share(id = 2, folderId = 1, participant = "family", type = 1, canWrite = false, canShare = false)
                ),
                folderPublicLink = "https://cloud.example.com/s/abc"
            ),
            actions = ShareFolderActions(
                onShareWith = { _, _, _ -> },
                onPermissionsChange = { _, _, _ -> },
                onRemove = {},
                onPublicLinkToggle = {},
                onCopyPublicLink = {}
            ),
            onDismiss = {}
        )
    }
}

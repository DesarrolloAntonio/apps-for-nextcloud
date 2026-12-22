package com.desarrollodroide.nextcloudapps.feature.bookmarks.share

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareActions
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareLoading
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareMessage
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.SharePickerRow
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareSectionLabel
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareSheet
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * The sheet shown on top of the app the link is shared from (Chrome, for example): editable
 * title, the address and the folder to save it in. Saving closes it; it does not open the app.
 */
@Composable
fun ShareBookmarkSheet(
    state: ShareBookmarkState,
    onTitleChange: (String) -> Unit,
    onFolderSelected: (Int) -> Unit,
    onSave: () -> Unit,
    onOpenApp: () -> Unit,
    onDismiss: () -> Unit
) {
    ShareSheet(
        title = stringResource(UiR.string.common_save_to_bookmarks),
        icon = Icons.Default.Bookmark,
        onDismiss = onDismiss
    ) {
        when (state) {
            ShareBookmarkState.Loading, is ShareBookmarkState.Saved -> ShareLoading()
            ShareBookmarkState.NotSignedIn -> ShareMessage(
                text = stringResource(R.string.bookmarks_sign_in_to_apps_for_nextcloud_first_to_save),
                action = stringResource(UiR.string.common_open_app),
                onAction = onOpenApp,
                onDismiss = onDismiss
            )
            ShareBookmarkState.NoLink -> ShareMessage(
                text = stringResource(R.string.bookmarks_theres_no_link_in_what_you_shared),
                onDismiss = onDismiss
            )
            is ShareBookmarkState.Ready -> {
                OutlinedTextField(
                    value = state.title,
                    onValueChange = onTitleChange,
                    label = { Text(stringResource(R.string.bookmarks_title)) },
                    placeholder = { Text(state.url, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = state.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 4.dp, top = 6.dp)
                )

                state.alreadySavedIn?.let { where ->
                    Text(
                        text = stringResource(
                            R.string.bookmarks_already_saved_in,
                            where.map { it.asString() }.joinToString(", ")
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.padding(start = 4.dp, top = 10.dp)
                    )
                }

                ShareSectionLabel(stringResource(R.string.bookmarks_folder))
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    item(key = ROOT_FOLDER_ID) {
                        SharePickerRow(
                            title = stringResource(UiR.string.common_no_folder),
                            icon = Icons.Default.FolderOff,
                            selected = state.selectedFolderId == ROOT_FOLDER_ID,
                            onClick = { onFolderSelected(ROOT_FOLDER_ID) }
                        )
                    }
                    items(state.folders, key = { it.id }) { folder ->
                        SharePickerRow(
                            title = folder.title,
                            icon = Icons.Default.Folder,
                            depth = folder.depth,
                            selected = state.selectedFolderId == folder.id,
                            onClick = { onFolderSelected(folder.id) }
                        )
                    }
                }

                ShareActions(error = state.error, isSaving = state.isSaving, onSave = onSave, onDismiss = onDismiss)
            }
        }
    }
}

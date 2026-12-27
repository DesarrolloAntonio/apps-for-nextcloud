package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.adaptive

import android.content.ClipData
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Edit
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.BookmarkDetailSheet
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs.*
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.parseTags
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksUiState
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.BookmarksViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConfirmDeleteDialog
import com.desarrollodroide.nextcloudapps.feature.ui.components.NameDialog
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.coroutines.launch

/** All the dialogs shared between the panes of the adaptive screen. */
@Composable
fun BookmarksDialogs(
    uiState: BookmarksUiState,
    viewModel: BookmarksViewModel,
    showCreateDialog: Boolean,
    onDismissCreate: () -> Unit,
    editingBookmark: Bookmark?,
    onDismissEdit: () -> Unit,
    bookmarkToDelete: Bookmark?,
    onDismissDelete: () -> Unit,
    bookmarkToMove: Bookmark?,
    onDismissMove: () -> Unit,
    tagToDelete: String?,
    onDismissTagDelete: () -> Unit,
    showBulkDeleteConfirm: Boolean,
    onDismissBulkDelete: () -> Unit,
    showBulkMoveDialog: Boolean,
    onDismissBulkMove: () -> Unit,
    showBulkTagDialog: Boolean,
    onDismissBulkTag: () -> Unit,
    showBulkFolderMoveDialog: Boolean = false,
    onDismissBulkFolderMove: () -> Unit = {},
    showBulkFolderDeleteConfirm: Boolean = false,
    onDismissBulkFolderDelete: () -> Unit = {},
    /** The detail sheet asks for confirmation through the same path as the ⋮ menu. */
    onRequestDelete: (Bookmark) -> Unit = {},
    onBookmarkClick: (Bookmark) -> Unit
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

    if (showCreateDialog) {
        CreateBookmarkDialog(
            folders = uiState.folders,
            currentUserId = uiState.currentUserId,
            writableSharedFolders = uiState.writableSharedFolders,
            // Preselect the folder the user is currently viewing (if any), like the iOS sheet.
            initialFolderId = uiState.selectedFolder?.id,
            onDismiss = onDismissCreate,
            onCreate = { url, title, description, tags, folderId ->
                viewModel.createBookmark(url, title, description, tags, folderId = folderId ?: -1)
                onDismissCreate()
            }
        )
    }

    editingBookmark?.let { bookmark ->
        EditBookmarkDialog(
            bookmark = bookmark,
            onDismiss = onDismissEdit,
            onSave = { title, url, description, tags ->
                viewModel.updateBookmark(bookmark, title, description, tags, url)
                onDismissEdit()
            }
        )
    }

    bookmarkToDelete?.let { bookmark ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.bookmarks_move_to_trash),
            text = stringResource(R.string.bookmarks_will_be_moved_to_the_trash_you_can_restore, bookmark.title),
            onDismiss = onDismissDelete,
            onConfirm = {
                viewModel.deleteBookmark(bookmark.id)
                onDismissDelete()
            },
            confirmText = stringResource(R.string.bookmarks_move_to_trash),
            confirmTestTag = "bm_dlg_delete_bookmark_confirm",
            cancelTestTag = "bm_dlg_delete_bookmark_cancel",
            isDestructive = false
        )
    }

    bookmarkToMove?.let { bookmark ->
        FolderPickerDialog(
            title = stringResource(R.string.bookmarks_move_bookmark),
            folders = uiState.folders,
            currentUserId = uiState.currentUserId,
            writableSharedFolders = uiState.writableSharedFolders,
            onDismiss = onDismissMove,
            onFolderSelected = { folderId ->
                viewModel.moveBookmarkToFolder(bookmark, folderId)
                onDismissMove()
            }
        )
    }

    // Folder dialogs
    if (uiState.showCreateFolderDialog) {
        NameDialog(
            title = stringResource(R.string.bookmarks_new_folder),
            icon = Icons.Default.CreateNewFolder,
            label = stringResource(UiR.string.common_folder_name),
            emptyError = stringResource(R.string.bookmarks_folder_name_cannot_be_empty),
            confirmText = stringResource(UiR.string.common_create),
            onDismiss = { viewModel.dismissCreateFolderDialog() },
            onConfirm = { title -> viewModel.createFolder(title) },
            placeholder = stringResource(R.string.bookmarks_my_folder),
            inputTestTag = "bm_dlg_create_folder_name",
            confirmTestTag = "bm_dlg_create_folder_confirm",
            cancelTestTag = "bm_dlg_create_folder_cancel"
        )
    }

    uiState.editingFolder?.let { folder ->
        NameDialog(
            title = stringResource(R.string.bookmarks_rename_folder),
            icon = Icons.Default.Edit,
            label = stringResource(UiR.string.common_folder_name),
            emptyError = stringResource(R.string.bookmarks_folder_name_cannot_be_empty),
            confirmText = stringResource(UiR.string.common_rename),
            onDismiss = { viewModel.dismissEditFolder() },
            onConfirm = { newTitle -> viewModel.renameFolder(folder, newTitle) },
            initialName = folder.title,
            inputTestTag = "bm_dlg_rename_folder_name",
            confirmTestTag = "bm_dlg_rename_folder_confirm",
            cancelTestTag = "bm_dlg_rename_folder_cancel"
        )
    }

    uiState.folderToDelete?.let { folder ->
        // Deleting a folder sends it to the trash with everything inside. The bookmarks do not show up there on their
        // own, but they come back when the folder is restored.
        ConfirmDeleteDialog(
            title = stringResource(R.string.bookmarks_move_folder_to_trash),
            text = stringResource(R.string.bookmarks_goes_to_the_trash_with_its_subfolders_and, folder.title),
            onDismiss = { viewModel.dismissDeleteFolder() },
            onConfirm = { viewModel.deleteFolder(folder) },
            confirmText = stringResource(R.string.bookmarks_move_to_trash),
            confirmTestTag = "bm_dlg_delete_folder_confirm",
            cancelTestTag = "bm_dlg_delete_folder_cancel"
        )
    }

    if (uiState.showMoveFolderPicker) {
        uiState.movingFolder?.let { folder ->
            FolderPickerDialog(
                title = stringResource(R.string.bookmarks_move_folder),
                folders = uiState.folders,
                currentUserId = uiState.currentUserId,
                writableSharedFolders = uiState.writableSharedFolders,
                excludeFolderId = folder.id,
                // Exclude its DESCENDANTS too: the server does not allow a folder inside itself (`PUT /folder/{id}`
                // with a descendant as `parent_folder` returns `Unsupported operation`), so they would be
                // destinations that always fail.
                excludeFolderIds = descendantsOf(folder.id, uiState.folders),
                onDismiss = { viewModel.dismissMoveFolderPicker() },
                onFolderSelected = { targetId ->
                    viewModel.moveFolder(folder, targetId)
                }
            )
        }
    }

    // Tag dialogs
    uiState.editingTag?.let { tag ->
        NameDialog(
            title = stringResource(R.string.bookmarks_rename_tag),
            icon = Icons.AutoMirrored.Filled.Label,
            label = stringResource(R.string.bookmarks_tag_name),
            emptyError = stringResource(R.string.bookmarks_tag_name_cannot_be_empty),
            confirmText = stringResource(UiR.string.common_rename),
            onDismiss = { viewModel.dismissEditTag() },
            onConfirm = { newTag -> viewModel.renameTag(tag, newTag) },
            initialName = tag,
            inputTestTag = "bm_dlg_rename_tag_name",
            cancelTestTag = "bm_dlg_rename_tag_cancel"
        )
    }

    tagToDelete?.let { tag ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.bookmarks_delete_tag),
            text = stringResource(R.string.bookmarks_are_you_sure_you_want_to_delete_the_tag_it, tag),
            onDismiss = onDismissTagDelete,
            onConfirm = {
                viewModel.deleteTag(tag)
                onDismissTagDelete()
            }
        )
    }

    // Folder details dialog
    uiState.folderToShowDetails?.let { folder ->
        FolderDetailsDialog(
            folder = folder,
            bookmarkCount = uiState.folderCounts[folder.id] ?: 0,
            onDismiss = { viewModel.dismissFolderDetails() }
        )
    }

    // Share folder dialog
    uiState.sharingFolder?.let { folder ->
        ShareFolderDialog(
            folderTitle = folder.title,
            shares = uiState.folderShares,
            publicLink = uiState.folderPublicLink,
            isLoading = uiState.isLoadingShares,
            onDismiss = { viewModel.dismissShareFolder() },
            onShareWithUser = { username, canWrite, canShare ->
                viewModel.shareWithUser(username, canWrite, canShare)
            },
            onUpdatePermissions = { shareId, canWrite, canShare ->
                viewModel.updateSharePermissions(shareId, canWrite, canShare)
            },
            onDeleteShare = { viewModel.deleteShare(it) },
            onTogglePublicLink = { viewModel.togglePublicLink() },
            // The dialog cannot show the public link in full or let it be selected, so copying is the only way to use
            // it.
            onCopyPublicLink = { link ->
                val clip = ClipData.newPlainText("plain text", link)
                scope.launch { clipboard.setClipEntry(clip.toClipEntry()) }
            }
        )
    }

    // Bookmark detail sheet
    uiState.selectedBookmark?.let { bookmark ->
SelectionContainer {
            BookmarkDetailSheet(
                bookmark = bookmark,
                availableTags = uiState.tags,
                allFolders = uiState.folders,
                onDismiss = { viewModel.selectBookmark(null) },
                onSave = { title, description, tags, url ->
                    viewModel.updateBookmark(bookmark, title, description, tags, url)
                },
                onOpenUrl = {
                    viewModel.clickBookmark(bookmark)
                    onBookmarkClick(bookmark)
                },
                // Deleting from here asks for confirmation too, like the ⋮ menu and the bulk action.
                onDelete = {
                    viewModel.selectBookmark(null)
                    onRequestDelete(bookmark)
                }
            )
        }
    }

    // Bulk operation dialogs
    if (showBulkDeleteConfirm) {
        val count = uiState.selectedBookmarks.size
        ConfirmDeleteDialog(
            title = pluralStringResource(R.plurals.bookmarks_move_bookmarks_to_trash, count, count),
            // With one bookmark selected, both the title and the body must be singular.
            text = stringResource(
                if (count == 1) R.string.bookmarks_this_bookmark_will_be_moved_to_the_trash
                else R.string.bookmarks_selected_bookmarks_will_be_moved_to_the
            ),
            onDismiss = onDismissBulkDelete,
            onConfirm = {
                viewModel.deleteSelectedBookmarks()
                onDismissBulkDelete()
            },
            confirmText = stringResource(R.string.bookmarks_move_to_trash),
            isDestructive = false
        )
    }

    // Deleting folders in bulk asks for confirmation (what is inside goes with the folder), just
    // like deleting a single one.
    if (showBulkFolderDeleteConfirm) {
        val count = uiState.selectedFolders.size
        ConfirmDeleteDialog(
            title = pluralStringResource(R.plurals.bookmarks_delete_folders, count, count),
            text = stringResource(
                if (count == 1) R.string.bookmarks_the_folder_and_the_bookmarks_inside_it_will
                else R.string.bookmarks_the_folders_and_the_bookmarks_inside_them
            ),
            onDismiss = onDismissBulkFolderDelete,
            onConfirm = {
                viewModel.deleteSelectedFolders()
                onDismissBulkFolderDelete()
            },
            isDestructive = false
        )
    }

    if (showBulkMoveDialog) {
        FolderPickerDialog(
            title = pluralStringResource(
                R.plurals.bookmarks_move_bookmarks,
                uiState.selectedBookmarks.size,
                uiState.selectedBookmarks.size
            ),
            folders = uiState.folders,
            currentUserId = uiState.currentUserId,
            writableSharedFolders = uiState.writableSharedFolders,
            onDismiss = onDismissBulkMove,
            onFolderSelected = { folderId ->
                viewModel.moveSelectedToFolder(folderId)
                onDismissBulkMove()
            }
        )
    }

    if (showBulkFolderMoveDialog) {
        FolderPickerDialog(
            title = pluralStringResource(
                R.plurals.bookmarks_move_folders,
                uiState.selectedFolders.size,
                uiState.selectedFolders.size
            ),
            folders = uiState.folders,
            currentUserId = uiState.currentUserId,
            writableSharedFolders = uiState.writableSharedFolders,
            excludeFolderIds = uiState.selectedFolders,
            onDismiss = onDismissBulkFolderMove,
            onFolderSelected = { folderId ->
                viewModel.moveSelectedFolders(folderId)
                onDismissBulkFolderMove()
            }
        )
    }

    if (showBulkTagDialog) {
        BulkTagDialog(
            availableTags = uiState.tags,
            onDismiss = onDismissBulkTag,
            onApply = { tags ->
                viewModel.addTagsToSelected(tags)
                onDismissBulkTag()
            }
        )
    }
}

@Composable
private fun BulkTagDialog(
    availableTags: List<String>,
    onDismiss: () -> Unit,
    onApply: (List<String>) -> Unit
) {
    var tagsText by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        // Without `imePadding` the buttons are hidden UNDER the keyboard.
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bookmarks_add_tags_title_case)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    label = { Text(stringResource(R.string.bookmarks_tags_comma_separated)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                if (availableTags.isNotEmpty()) {
                    Text(
                        stringResource(R.string.bookmarks_suggestions),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(availableTags.take(10)) { tag ->
                            AssistChip(
                                onClick = {
                                    tagsText = if (tagsText.isBlank()) tag
                                    else "$tagsText, $tag"
                                },
                                label = { Text(tag, fontSize = 12.sp) },
                                modifier = Modifier.height(28.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val tags = parseTags(tagsText, known = availableTags)
                    if (tags.isNotEmpty()) onApply(tags)
                },
                enabled = tagsText.isNotBlank()
            ) {
                Text(stringResource(UiR.string.common_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(UiR.string.common_cancel))
            }
        }
    )
}

/**
 * The ids of everything under [root], at any depth.
 *
 * It walks `parentFolder` over the flat list instead of `children`, which can be null in `uiState`.
 * The loop stops when a pass adds nothing, so a cycle in the data (the server does not allow
 * creating one, but the local cache could carry it) cannot hang it.
 */
private fun descendantsOf(root: Int, all: List<Folder>): Set<Int> {
    val found = mutableSetOf(root)
    do {
        val before = found.size
        all.forEach { if (it.parentFolder in found) found += it.id }
    } while (found.size != before)
    return found - root
}

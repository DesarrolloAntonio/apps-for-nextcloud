package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.adaptive

import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.BookmarkDetailSheet
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs.AddTagsDialog
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs.CreateBookmarkDialog
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs.EditBookmarkDialog
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs.FolderDetailsDialog
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs.FolderPickerDialog
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs.ShareFolderActions
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs.ShareFolderDialog
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksUiState
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.canManage
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.destinationsFor
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.BookmarksViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConfirmDeleteDialog
import com.desarrollodroide.nextcloudapps.feature.ui.components.NameDialog
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import java.io.Serializable

/**
 * What the screen opens on top of the panes, apart from what the ViewModel has open.
 *
 * It is saved when the Activity is recreated, so the bookmarks go by their id and are looked up in the state.
 */
sealed interface BookmarksDialog : Serializable {
    data object New : BookmarksDialog
    data class Edit(val bookmarkId: Int) : BookmarksDialog
    data class Move(val bookmarkId: Int) : BookmarksDialog
    data class Delete(val bookmarkId: Int) : BookmarksDialog
    data class DeleteForever(val bookmarkId: Int) : BookmarksDialog
    data class DeleteTag(val tag: String) : BookmarksDialog

    // Of the bookmarks that are ticked.
    data object TagSelection : BookmarksDialog
    data object MoveSelection : BookmarksDialog
    data object DeleteSelection : BookmarksDialog

    // Of the folders that are ticked.
    data object MoveFolders : BookmarksDialog
    data object DeleteFolders : BookmarksDialog
}

/** All the dialogs shared between the panes of the adaptive screen. */
@Composable
internal fun BookmarksDialogs(
    state: BookmarksUiState,
    viewModel: BookmarksViewModel,
    dialog: BookmarksDialog?,
    /** Null closes it. */
    onDialogChange: (BookmarksDialog?) -> Unit,
    onOpenUrl: (Bookmark) -> Unit
) {
    val onDismiss = { onDialogChange(null) }
    when (dialog) {
        null -> Unit
        BookmarksDialog.New -> NewBookmark(state, viewModel, onDismiss)
        is BookmarksDialog.Edit ->
            state.bookmark(dialog.bookmarkId)?.let { EditBookmark(it, viewModel, onDismiss) }
        is BookmarksDialog.Move ->
            state.bookmark(dialog.bookmarkId)?.let { MoveBookmark(it, state, viewModel, onDismiss) }
        is BookmarksDialog.Delete ->
            state.bookmark(dialog.bookmarkId)?.let { DeleteBookmark(it, viewModel, onDismiss) }
        is BookmarksDialog.DeleteForever ->
            state.bookmark(dialog.bookmarkId)?.let { DeleteForever(it, viewModel, onDismiss) }
        is BookmarksDialog.DeleteTag -> DeleteTag(dialog.tag, viewModel, onDismiss)
        BookmarksDialog.TagSelection -> TagSelection(state, viewModel, onDismiss)
        BookmarksDialog.MoveSelection -> MoveSelection(state, viewModel, onDismiss)
        BookmarksDialog.DeleteSelection -> DeleteSelection(state.selectedBookmarks.size, viewModel, onDismiss)
        BookmarksDialog.MoveFolders -> MoveFolders(state, viewModel, onDismiss)
        BookmarksDialog.DeleteFolders -> DeleteFolders(state.selectedFolders.size, viewModel, onDismiss)
    }

    if (state.showCreateFolderDialog) NewFolder(viewModel)
    state.editingFolder?.let { RenameFolder(it, viewModel) }
    state.movingFolder?.takeIf { state.showMoveFolderPicker }?.let { MoveFolder(it, state, viewModel) }
    state.folderToDelete?.let { DeleteFolder(it, viewModel) }
    state.sharingFolder?.let { ShareFolder(it, state, viewModel) }
    state.folderToShowDetails?.let { folder ->
        FolderDetailsDialog(
            folder = folder,
            bookmarkCount = state.folderCounts[folder.id] ?: 0,
            onDismiss = viewModel::dismissFolderDetails
        )
    }

    state.editingTag?.let { RenameTag(it, viewModel) }

    state.selectedBookmark?.let { bookmark ->
        BookmarkDetails(
            bookmark = bookmark,
            state = state,
            viewModel = viewModel,
            onOpenUrl = onOpenUrl,
            onDelete = { onDialogChange(BookmarksDialog.Delete(bookmark.id)) }
        )
    }
}

private fun BookmarksUiState.bookmark(id: Int): Bookmark? =
    bookmarks.find { it.id == id } ?: selectedBookmark?.takeIf { it.id == id }

// region A bookmark

@Composable
private fun NewBookmark(state: BookmarksUiState, viewModel: BookmarksViewModel, onDismiss: () -> Unit) {
    CreateBookmarkDialog(
        folders = remember(state.folders, state.currentUserId, state.writableSharedFolders) {
            state.folders.destinationsFor(state.currentUserId, state.writableSharedFolders)
        },
        // The one the user is in, like the iOS sheet.
        initialFolderId = state.selectedFolder?.id,
        onDismiss = onDismiss,
        onCreate = { url, title, description, tags, folderId ->
            viewModel.createBookmark(url, title, description, tags, folderId = folderId ?: -1)
            onDismiss()
        }
    )
}

@Composable
private fun EditBookmark(bookmark: Bookmark, viewModel: BookmarksViewModel, onDismiss: () -> Unit) {
    EditBookmarkDialog(
        bookmark = bookmark,
        onDismiss = onDismiss,
        onSave = { title, url, description, tags ->
            viewModel.updateBookmark(bookmark, title, description, tags, url)
            onDismiss()
        }
    )
}

@Composable
private fun MoveBookmark(
    bookmark: Bookmark,
    state: BookmarksUiState,
    viewModel: BookmarksViewModel,
    onDismiss: () -> Unit
) {
    FolderPickerDialog(
        title = stringResource(R.string.bookmarks_move_bookmark),
        folders = state.folders,
        canChoose = state::canManage,
        onDismiss = onDismiss,
        onFolderSelected = { folderId ->
            viewModel.moveBookmarkToFolder(bookmark, folderId)
            onDismiss()
        }
    )
}

@Composable
private fun DeleteBookmark(bookmark: Bookmark, viewModel: BookmarksViewModel, onDismiss: () -> Unit) {
    ConfirmDeleteDialog(
        title = stringResource(R.string.bookmarks_move_to_trash),
        text = stringResource(R.string.bookmarks_will_be_moved_to_the_trash_you_can_restore, bookmark.title),
        onDismiss = onDismiss,
        onConfirm = {
            viewModel.deleteBookmark(bookmark.id)
            onDismiss()
        },
        confirmText = stringResource(R.string.bookmarks_move_to_trash),
        confirmTestTag = "bm_dlg_delete_bookmark_confirm",
        cancelTestTag = "bm_dlg_delete_bookmark_cancel",
        isDestructive = false
    )
}

/** From the trash, with no way back. */
@Composable
private fun DeleteForever(bookmark: Bookmark, viewModel: BookmarksViewModel, onDismiss: () -> Unit) {
    ConfirmDeleteDialog(
        title = stringResource(R.string.bookmarks_delete_permanently_question),
        text = stringResource(
            R.string.bookmarks_will_be_permanently_deleted_this_action,
            bookmark.title.ifBlank { bookmark.url }
        ),
        icon = Icons.Default.DeleteForever,
        onDismiss = onDismiss,
        onConfirm = {
            viewModel.permanentlyDeleteBookmark(bookmark)
            onDismiss()
        }
    )
}

@Composable
private fun BookmarkDetails(
    bookmark: Bookmark,
    state: BookmarksUiState,
    viewModel: BookmarksViewModel,
    onOpenUrl: (Bookmark) -> Unit,
    onDelete: () -> Unit
) {
    SelectionContainer {
        BookmarkDetailSheet(
            bookmark = bookmark,
            availableTags = state.tags,
            allFolders = state.folders,
            onDismiss = { viewModel.selectBookmark(null) },
            onSave = { title, description, tags, url ->
                viewModel.updateBookmark(bookmark, title, description, tags, url)
            },
            onOpenUrl = {
                viewModel.clickBookmark(bookmark)
                onOpenUrl(bookmark)
            },
            // Deleting from here asks for confirmation too, like the ⋮ menu and the bulk action.
            onDelete = {
                viewModel.selectBookmark(null)
                onDelete()
            }
        )
    }
}

// endregion

// region The bookmarks that are ticked

@Composable
private fun TagSelection(state: BookmarksUiState, viewModel: BookmarksViewModel, onDismiss: () -> Unit) {
    AddTagsDialog(
        availableTags = state.tags,
        onDismiss = onDismiss,
        onApply = { tags ->
            viewModel.addTagsToSelected(tags)
            onDismiss()
        }
    )
}

@Composable
private fun MoveSelection(state: BookmarksUiState, viewModel: BookmarksViewModel, onDismiss: () -> Unit) {
    val count = state.selectedBookmarks.size
    FolderPickerDialog(
        title = pluralStringResource(R.plurals.bookmarks_move_bookmarks, count, count),
        folders = state.folders,
        canChoose = state::canManage,
        onDismiss = onDismiss,
        onFolderSelected = { folderId ->
            viewModel.moveSelectedToFolder(folderId)
            onDismiss()
        }
    )
}

@Composable
private fun DeleteSelection(count: Int, viewModel: BookmarksViewModel, onDismiss: () -> Unit) {
    ConfirmDeleteDialog(
        title = pluralStringResource(R.plurals.bookmarks_move_bookmarks_to_trash, count, count),
        // With one bookmark selected, both the title and the body must be singular.
        text = stringResource(
            if (count == 1) R.string.bookmarks_this_bookmark_will_be_moved_to_the_trash
            else R.string.bookmarks_selected_bookmarks_will_be_moved_to_the
        ),
        onDismiss = onDismiss,
        onConfirm = {
            viewModel.deleteSelectedBookmarks()
            onDismiss()
        },
        confirmText = stringResource(R.string.bookmarks_move_to_trash),
        isDestructive = false
    )
}

// endregion

// region Folders

@Composable
private fun NewFolder(viewModel: BookmarksViewModel) {
    NameDialog(
        title = stringResource(R.string.bookmarks_new_folder),
        icon = Icons.Default.CreateNewFolder,
        label = stringResource(UiR.string.common_folder_name),
        emptyError = stringResource(R.string.bookmarks_folder_name_cannot_be_empty),
        confirmText = stringResource(UiR.string.common_create),
        onDismiss = viewModel::dismissCreateFolderDialog,
        onConfirm = viewModel::createFolder,
        placeholder = stringResource(R.string.bookmarks_my_folder),
        inputTestTag = "bm_dlg_create_folder_name",
        confirmTestTag = "bm_dlg_create_folder_confirm",
        cancelTestTag = "bm_dlg_create_folder_cancel"
    )
}

@Composable
private fun RenameFolder(folder: Folder, viewModel: BookmarksViewModel) {
    NameDialog(
        title = stringResource(R.string.bookmarks_rename_folder),
        icon = Icons.Default.Edit,
        label = stringResource(UiR.string.common_folder_name),
        emptyError = stringResource(R.string.bookmarks_folder_name_cannot_be_empty),
        confirmText = stringResource(UiR.string.common_rename),
        onDismiss = viewModel::dismissEditFolder,
        onConfirm = { newTitle -> viewModel.renameFolder(folder, newTitle) },
        initialName = folder.title,
        inputTestTag = "bm_dlg_rename_folder_name",
        confirmTestTag = "bm_dlg_rename_folder_confirm",
        cancelTestTag = "bm_dlg_rename_folder_cancel"
    )
}

/** The server does not allow a folder inside itself. Without it there is no way to the ones it has inside either. */
@Composable
private fun MoveFolder(folder: Folder, state: BookmarksUiState, viewModel: BookmarksViewModel) {
    FolderPickerDialog(
        title = stringResource(R.string.bookmarks_move_folder),
        folders = state.folders,
        canChoose = { it.id != folder.id && state.canManage(it) },
        onDismiss = viewModel::dismissMoveFolderPicker,
        onFolderSelected = { targetId -> viewModel.moveFolder(folder, targetId) }
    )
}

@Composable
private fun MoveFolders(state: BookmarksUiState, viewModel: BookmarksViewModel, onDismiss: () -> Unit) {
    val count = state.selectedFolders.size
    FolderPickerDialog(
        title = pluralStringResource(R.plurals.bookmarks_move_folders, count, count),
        folders = state.folders,
        canChoose = { it.id !in state.selectedFolders && state.canManage(it) },
        onDismiss = onDismiss,
        onFolderSelected = { folderId ->
            viewModel.moveSelectedFolders(folderId)
            onDismiss()
        }
    )
}

/**
 * Deleting a folder sends it to the trash with everything inside. The bookmarks do not show up there on their own, but
 * they come back when the folder is restored.
 */
@Composable
private fun DeleteFolder(folder: Folder, viewModel: BookmarksViewModel) {
    ConfirmDeleteDialog(
        title = stringResource(R.string.bookmarks_move_folder_to_trash),
        text = stringResource(R.string.bookmarks_goes_to_the_trash_with_its_subfolders_and, folder.title),
        onDismiss = viewModel::dismissDeleteFolder,
        onConfirm = { viewModel.deleteFolder(folder) },
        confirmText = stringResource(R.string.bookmarks_move_to_trash),
        confirmTestTag = "bm_dlg_delete_folder_confirm",
        cancelTestTag = "bm_dlg_delete_folder_cancel"
    )
}

/** Several ask for confirmation (what is inside goes with the folder), just like a single one. */
@Composable
private fun DeleteFolders(count: Int, viewModel: BookmarksViewModel, onDismiss: () -> Unit) {
    ConfirmDeleteDialog(
        title = pluralStringResource(R.plurals.bookmarks_delete_folders, count, count),
        text = stringResource(
            if (count == 1) R.string.bookmarks_the_folder_and_the_bookmarks_inside_it_will
            else R.string.bookmarks_the_folders_and_the_bookmarks_inside_them
        ),
        onDismiss = onDismiss,
        onConfirm = {
            viewModel.deleteSelectedFolders()
            onDismiss()
        },
        isDestructive = false
    )
}

@Composable
private fun ShareFolder(folder: Folder, state: BookmarksUiState, viewModel: BookmarksViewModel) {
    ShareFolderDialog(
        folder = folder,
        state = state,
        actions = ShareFolderActions(
            onShareWith = viewModel::shareWithUser,
            onPermissionsChange = viewModel::updateSharePermissions,
            onRemove = viewModel::deleteShare,
            onPublicLinkToggle = viewModel::togglePublicLink,
            // The dialog cannot show the public link in full or let it be selected, so copying is the only way to use
            // it.
            onCopyPublicLink = rememberCopyText()
        ),
        onDismiss = viewModel::dismissShareFolder
    )
}

// endregion

// region Tags

@Composable
private fun RenameTag(tag: String, viewModel: BookmarksViewModel) {
    NameDialog(
        title = stringResource(R.string.bookmarks_rename_tag),
        icon = Icons.AutoMirrored.Filled.Label,
        label = stringResource(R.string.bookmarks_tag_name),
        emptyError = stringResource(R.string.bookmarks_tag_name_cannot_be_empty),
        confirmText = stringResource(UiR.string.common_rename),
        onDismiss = viewModel::dismissEditTag,
        onConfirm = { newTag -> viewModel.renameTag(tag, newTag) },
        initialName = tag,
        inputTestTag = "bm_dlg_rename_tag_name",
        cancelTestTag = "bm_dlg_rename_tag_cancel"
    )
}

@Composable
private fun DeleteTag(tag: String, viewModel: BookmarksViewModel, onDismiss: () -> Unit) {
    ConfirmDeleteDialog(
        title = stringResource(R.string.bookmarks_delete_tag),
        text = stringResource(R.string.bookmarks_are_you_sure_you_want_to_delete_the_tag_it, tag),
        onDismiss = onDismiss,
        onConfirm = {
            viewModel.deleteTag(tag)
            onDismiss()
        }
    )
}

// endregion

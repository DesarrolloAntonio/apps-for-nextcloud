package com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel

import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksUiState
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder

/** The folder with that id, at any level of the tree. */
internal fun List<Folder>.find(folderId: Int): Folder? =
    firstNotNullOfOrNull { if (it.id == folderId) it else it.children.orEmpty().find(folderId) }

/** Is the open folder [folderId], or inside it? */
internal fun BookmarksUiState.isInside(folderId: Int): Boolean =
    generateSequence(selectedFolder) { folders.find(it.parentFolder) }
        .take(MAX_FOLDER_DEPTH)
        .any { it.id == folderId }

/** With the folders as they are now. The open one and the ones above it are copies, so they follow their own. */
internal fun BookmarksUiState.withFolders(tree: List<Folder>): BookmarksUiState = copy(
    folders = tree,
    selectedFolder = selectedFolder?.let { tree.follow(it, before = folders) },
    folderStack = folderStack.map { tree.follow(it, before = folders) }
)

/**
 * [open] as it is in this tree, or as it was if it is no longer there.
 *
 * One created offline has another id once it is uploaded: it is the one that has appeared in its place with its name.
 *
 * @param before the previous tree.
 */
private fun List<Folder>.follow(open: Folder, before: List<Folder>): Folder {
    find(open.id)?.let { return it }
    val wasOnServer = open.id >= ROOT_FOLDER_ID
    if (wasOnServer) return open
    // The one it is in may have been uploaded at the same time.
    val parentId = before.find(open.parentFolder)?.let { follow(it, before).id } ?: open.parentFolder
    val siblings = if (parentId == ROOT_FOLDER_ID) this else find(parentId)?.children.orEmpty()
    return siblings.singleOrNull { it.title == open.title && before.find(it.id) == null } ?: open
}

/** A guard against a cycle in the tree, not a limit anybody reaches. */
private const val MAX_FOLDER_DEPTH = 100

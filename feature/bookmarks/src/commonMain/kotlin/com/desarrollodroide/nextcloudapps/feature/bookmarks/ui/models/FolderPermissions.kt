package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models

import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder

/**
 * Can [userId] **manage** this folder (rename, move, delete, share) and put things in it? The own ones, and the ones
 * shared with write access, as on the web.
 *
 * While it is not known who the user is, a folder with an owner counts as somebody else's: the server could refuse the
 * change.
 *
 * @param writableShared the folders of other users that can be changed. See `BookmarksUiState.writableSharedFolders`.
 */
fun Folder.canBeChangedBy(userId: String?, writableShared: Set<Int>): Boolean =
    this.userId == null || this.userId == userId || id in writableShared

/** The same, for the user of this screen. */
fun BookmarksUiState.canManage(folder: Folder): Boolean = folder.canBeChangedBy(currentUserId, writableSharedFolders)

/** A folder of a flat list, with its depth in the tree. */
data class FolderInList(val folder: Folder, val depth: Int)

/**
 * The folders where [userId] can put something, in the order of the tree. One that cannot be changed takes what is
 * inside it with it.
 */
fun List<Folder>.destinationsFor(userId: String?, writableShared: Set<Int>, depth: Int = 0): List<FolderInList> =
    filter { it.canBeChangedBy(userId, writableShared) }.flatMap { folder ->
        listOf(FolderInList(folder, depth)) +
            folder.children.orEmpty().destinationsFor(userId, writableShared, depth + 1)
    }

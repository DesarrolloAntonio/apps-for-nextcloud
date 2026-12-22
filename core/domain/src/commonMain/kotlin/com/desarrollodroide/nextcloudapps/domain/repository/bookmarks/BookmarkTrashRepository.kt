package com.desarrollodroide.nextcloudapps.domain.repository.bookmarks

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder

/** What is in the trash of Bookmarks. */
interface BookmarkTrashRepository {
    /** List soft-deleted bookmarks currently in the user's trash. */
    suspend fun getDeletedBookmarks(account: NextcloudAccount): Result<List<Bookmark>>

    /** List soft-deleted folders currently in the user's trash. */
    suspend fun getDeletedFolders(account: NextcloudAccount): Result<List<Folder>>

    /** Restore a soft-deleted bookmark to the folder it belonged to. */
    suspend fun restoreBookmark(
        account: NextcloudAccount,
        folderId: Int,
        bookmarkId: Int
    ): Result<Unit>

    /** Restore a soft-deleted folder to its original parent. */
    suspend fun restoreFolder(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Unit>

    /**
     * Empties the whole trash in a single server-side call (`DELETE /folder/deleted`), the same way
     * the Nextcloud Bookmarks web client does it.
     *
     * Preferred over looping [permanentlyDeleteBookmark] / [permanentlyDeleteFolder] over a list
     * built on the client: the server decides what is in the trash, so the purge can't be aimed at
     * anything else, and it isn't limited to whatever the UI happens to have loaded.
     */
    suspend fun emptyTrash(account: NextcloudAccount): Result<Unit>

    /** Permanently delete a bookmark that is already in trash. */
    suspend fun permanentlyDeleteBookmark(
        account: NextcloudAccount,
        folderId: Int,
        bookmarkId: Int
    ): Result<Unit>

    /** Permanently delete a folder that is already in trash. */
    suspend fun permanentlyDeleteFolder(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Unit>
}

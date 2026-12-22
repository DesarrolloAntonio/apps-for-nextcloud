package com.desarrollodroide.nextcloudapps.domain.repository.bookmarks

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest
import kotlinx.coroutines.flow.Flow

/** Everything Bookmarks reads and writes. The parts can be asked for on their own. */
interface BookmarksRepository :
    BookmarkFoldersRepository,
    BookmarkTagsRepository,
    BookmarkSharesRepository,
    BookmarkTrashRepository {

    suspend fun getBookmarks(
        account: NextcloudAccount,
        tags: List<String> = emptyList(),
        folder: Int = -1,
        url: String? = null,
        page: Int = 0,
        limit: Int = 10,
        sortBy: String = "lastmodified",
        search: List<String> = emptyList(),
        conjunction: String = "or",
        unavailable: Boolean? = null,
        archived: Boolean? = null,
        untagged: Boolean? = null,
        duplicated: Boolean? = null,
        /** When true, request ONLY root ("No folder") bookmarks via an explicit `folder=-1` query. */
        rootOnly: Boolean = false
    ): Result<List<Bookmark>>

    /**
     * Prunes the local cache after a COMPLETE full sync: deletes SYNCED bookmarks whose id is not in
     * [serverIds] (i.e. removed on the server / another device). Offline-pending rows are never
     * touched. Callers MUST pass the id set from a full, successful paged fetch — never a partial one,
     * or live bookmarks would be wrongly deleted.
     */
    suspend fun pruneBookmarksNotIn(
        account: NextcloudAccount,
        serverIds: List<Int>
    ): Result<Unit>

    suspend fun createBookmark(
        account: NextcloudAccount,
        url: String,
        title: String? = null,
        description: String? = null,
        tags: List<String> = emptyList(),
        folders: List<Int> = emptyList()
    ): Result<Bookmark>
    

    suspend fun getBookmark(
        account: NextcloudAccount,
        bookmarkId: Int
    ): Result<Bookmark>
    

    suspend fun updateBookmark(
        account: NextcloudAccount,
        bookmarkId: Int,
        request: UpdateBookmarkRequest
    ): Result<Bookmark>
    

    suspend fun deleteBookmark(
        account: NextcloudAccount,
        bookmarkId: Int
    ): Result<Unit>

    suspend fun clickBookmark(
        account: NextcloudAccount,
        url: String
    ): Result<Unit>
    

    fun observeBookmarks(
        account: NextcloudAccount,
        folder: Int = -1
    ): Flow<List<Bookmark>>
    

    suspend fun clearLocalCache()
}

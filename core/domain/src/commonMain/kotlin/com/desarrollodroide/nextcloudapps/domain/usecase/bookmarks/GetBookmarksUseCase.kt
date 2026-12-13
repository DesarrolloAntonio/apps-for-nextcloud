package com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks

import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import kotlinx.coroutines.flow.Flow

class GetBookmarksUseCase(
    private val bookmarksRepository: BookmarksRepository
) {
    suspend operator fun invoke(
        account: NextcloudAccount,
        folder: Int = -1,
        tags: List<String> = emptyList(),
        page: Int = 0,
        limit: Int = 30,
        sortBy: String = "lastmodified",
        search: String? = null
    ): Result<List<Bookmark>> {
        val searchTerms = search?.split(" ")?.filter { it.isNotBlank() } ?: emptyList()
        
        return bookmarksRepository.getBookmarks(
            account = account,
            folder = folder,
            tags = tags,
            page = page,
            limit = limit,
            sortBy = sortBy,
            search = searchTerms
        )
    }
    
    fun observeBookmarks(
        account: NextcloudAccount,
        folder: Int = -1
    ): Flow<List<Bookmark>> {
        return bookmarksRepository.observeBookmarks(account, folder)
    }

    /**
     * Prune step of the sync: after a COMPLETE successful full fetch, drop SYNCED bookmarks that are
     * no longer on the server (removed on the web / another device). [serverIds] must be the ids from
     * the whole paged fetch — never a partial page. Offline-pending rows are preserved.
     */
    suspend fun pruneBookmarksNotIn(
        account: NextcloudAccount,
        serverIds: List<Int>
    ): Result<Unit> {
        return bookmarksRepository.pruneBookmarksNotIn(account, serverIds)
    }
    
    suspend fun searchBookmarks(
        account: NextcloudAccount,
        query: String,
        tags: List<String> = emptyList(),
        folder: Int = -1
    ): Result<List<Bookmark>> {
        return bookmarksRepository.searchBookmarks(
            account = account,
            query = query,
            tags = tags,
            folder = folder
        )
    }
    
    suspend fun getArchivedBookmarks(
        account: NextcloudAccount,
        limit: Int = 50
    ): Result<List<Bookmark>> {
        return bookmarksRepository.getBookmarks(
            account = account,
            archived = true,
            limit = limit
        )
    }
    
    suspend fun getUnavailableBookmarks(
        account: NextcloudAccount,
        limit: Int = 50
    ): Result<List<Bookmark>> {
        return bookmarksRepository.getBookmarks(
            account = account,
            unavailable = true,
            limit = limit
        )
    }
    
    suspend fun getUntaggedBookmarks(
        account: NextcloudAccount,
        limit: Int = 50
    ): Result<List<Bookmark>> {
        return bookmarksRepository.getBookmarks(
            account = account,
            untagged = true,
            limit = limit
        )
    }
    
    suspend fun getDuplicatedBookmarks(
        account: NextcloudAccount,
        limit: Int = 50
    ): Result<List<Bookmark>> {
        return bookmarksRepository.getBookmarks(
            account = account,
            duplicated = true,
            limit = limit
        )
    }

    /**
     * Bookmarks in the root ("No folder") — i.e. not filed under any folder.
     *
     * Uses an explicit `folder=-1` server query (via [rootOnly]) instead of the historical
     * "omit -1 = all" behaviour.
     *
     * VERIFY (NAS): `?folder=-1` returning root-only is UNVERIFIED against the server. If the
     * NAS returns ALL bookmarks for folder=-1, switch to filtering locally here with
     * `it.folders.contains(-1)` (root bookmarks carry `folders: [-1]` per the Bookmarks API).
     */
    suspend fun getRootBookmarks(
        account: NextcloudAccount,
        limit: Int = 100,
        sortBy: String = "lastmodified",
        search: String? = null
    ): Result<List<Bookmark>> {
        val searchTerms = search?.split(" ")?.filter { it.isNotBlank() } ?: emptyList()
        return bookmarksRepository.getBookmarks(
            account = account,
            rootOnly = true,
            limit = limit,
            sortBy = sortBy,
            search = searchTerms
        )
    }

    /** Folders shared with the current user by other accounts. */
    /** Sólo los ids — ver [BookmarksRepository.getSharedWithMeFolderIds]. */
    suspend fun getSharedWithMeFolderIds(account: NextcloudAccount): Result<List<Int>> =
        bookmarksRepository.getSharedWithMeFolderIds(account)

    suspend fun getSharedWithMeFolders(
        account: NextcloudAccount
    ): Result<List<Folder>> {
        return bookmarksRepository.getSharedWithMeFolders(account = account)
    }

    /** Bookmarks currently in the user's trash (soft-deleted). */
    suspend fun getDeletedBookmarks(account: NextcloudAccount): Result<List<Bookmark>> =
        bookmarksRepository.getDeletedBookmarks(account)

    /** Folders currently in the user's trash (soft-deleted). */
    suspend fun getDeletedFolders(account: NextcloudAccount): Result<List<Folder>> =
        bookmarksRepository.getDeletedFolders(account)
}

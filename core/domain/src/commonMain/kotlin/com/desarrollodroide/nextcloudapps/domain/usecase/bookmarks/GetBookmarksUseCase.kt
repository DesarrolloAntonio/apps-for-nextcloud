package com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks

import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.BookmarksRepository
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

    /** Folders shared with the current user by other accounts. */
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

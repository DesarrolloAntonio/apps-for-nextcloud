package com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks

import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest

class ManageBookmarksUseCase(
    private val bookmarksRepository: BookmarksRepository
) {
    suspend fun createBookmark(
        account: NextcloudAccount,
        url: String,
        title: String? = null,
        description: String? = null,
        tags: List<String> = emptyList(),
        folders: List<Int> = emptyList()
    ): Result<Bookmark> {
        // Validate URL
        if (url.isBlank()) {
            return Result.failure(IllegalArgumentException("URL cannot be empty"))
        }
        
        if (!isValidUrl(url)) {
            return Result.failure(IllegalArgumentException("Invalid URL format"))
        }
        
        // Title validation
        title?.let {
            if (it.length > 1024) {
                return Result.failure(IllegalArgumentException("Title cannot exceed 1024 characters"))
            }
        }
        
        return bookmarksRepository.createBookmark(
            account = account,
            url = url,
            title = title,
            description = description,
            tags = tags,
            folders = folders
        )
    }
    
    suspend fun updateBookmark(
        account: NextcloudAccount,
        bookmarkId: Int,
        url: String? = null,
        title: String? = null,
        description: String? = null,
        tags: List<String>? = null,
        folders: List<Int>? = null
    ): Result<Bookmark> {
        // Validate URL if provided
        url?.let {
            if (it.isBlank()) {
                return Result.failure(IllegalArgumentException("URL cannot be empty"))
            }
            if (!isValidUrl(it)) {
                return Result.failure(IllegalArgumentException("Invalid URL format"))
            }
        }
        
        // Title validation if provided
        title?.let {
            if (it.length > 1024) {
                return Result.failure(IllegalArgumentException("Title cannot exceed 1024 characters"))
            }
        }
        
        val request = UpdateBookmarkRequest(
            url = url,
            title = title,
            description = description,
            tags = tags,
            folders = folders
        )
        
        return bookmarksRepository.updateBookmark(
            account = account,
            bookmarkId = bookmarkId,
            request = request
        )
    }
    
    suspend fun deleteBookmark(
        account: NextcloudAccount,
        bookmarkId: Int
    ): Result<Unit> {
        return bookmarksRepository.deleteBookmark(account, bookmarkId)
    }

    /** Restore a bookmark from trash back to the folder it belonged to. */
    suspend fun restoreBookmark(
        account: NextcloudAccount,
        folderId: Int,
        bookmarkId: Int
    ): Result<Unit> = bookmarksRepository.restoreBookmark(account, folderId, bookmarkId)

    /** Empty the whole trash server-side in one call. Cannot be undone. */
    suspend fun emptyTrash(account: NextcloudAccount): Result<Unit> =
        bookmarksRepository.emptyTrash(account)

    /** Permanently delete a bookmark that is already in trash. Cannot be undone. */
    suspend fun permanentlyDeleteBookmark(
        account: NextcloudAccount,
        folderId: Int,
        bookmarkId: Int
    ): Result<Unit> = bookmarksRepository.permanentlyDeleteBookmark(account, folderId, bookmarkId)

    suspend fun quickCreateBookmark(
        account: NextcloudAccount,
        url: String,
        title: String? = null
    ): Result<Bookmark> {
        if (url.isBlank()) {
            return Result.failure(IllegalArgumentException("URL cannot be empty"))
        }
        
        if (!isValidUrl(url)) {
            return Result.failure(IllegalArgumentException("Invalid URL format"))
        }
        
        return bookmarksRepository.quickCreateBookmark(account, url, title)
    }
    
    suspend fun clickBookmark(
        account: NextcloudAccount,
        url: String
    ): Result<Unit> {
        return bookmarksRepository.clickBookmark(account, url)
    }
    
    suspend fun addBookmarkToFolder(
        account: NextcloudAccount,
        bookmarkId: Int,
        folderId: Int
    ): Result<Unit> {
        return bookmarksRepository.addBookmarkToFolder(account, folderId, bookmarkId)
    }
    
    suspend fun removeBookmarkFromFolder(
        account: NextcloudAccount,
        bookmarkId: Int,
        folderId: Int
    ): Result<Unit> {
        return bookmarksRepository.removeBookmarkFromFolder(account, folderId, bookmarkId)
    }
    
    suspend fun exportBookmarks(
        account: NextcloudAccount
    ): Result<String> {
        return bookmarksRepository.exportBookmarks(account)
    }
    
    private fun isValidUrl(url: String): Boolean {
        return try {
            // Basic URL validation
            val regex = Regex("^(https?|ftp|file)://.*")
            regex.matches(url)
        } catch (e: Exception) {
            false
        }
    }
}

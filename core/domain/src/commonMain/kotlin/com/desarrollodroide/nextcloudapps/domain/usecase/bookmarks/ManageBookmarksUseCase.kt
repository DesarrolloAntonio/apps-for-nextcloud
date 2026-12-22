package com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks

import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest
import com.desarrollodroide.nextcloudapps.model.text.InvalidInputException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text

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
            return Result.failure(InvalidInputException(UiMessage.BOOKMARK_URL_EMPTY))
        }
        
        if (!isValidUrl(url)) {
            return Result.failure(InvalidInputException(UiMessage.BOOKMARK_URL_NOT_VALID))
        }
        
        // Title validation
        title?.let {
            if (it.length > 1024) {
                return Result.failure(InvalidInputException(UiMessage.BOOKMARK_TITLE_TOO_LONG.text(1024)))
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
                return Result.failure(InvalidInputException(UiMessage.BOOKMARK_URL_EMPTY))
            }
            if (!isValidUrl(it)) {
                return Result.failure(InvalidInputException(UiMessage.BOOKMARK_URL_NOT_VALID))
            }
        }
        
        // Title validation if provided
        title?.let {
            if (it.length > 1024) {
                return Result.failure(InvalidInputException(UiMessage.BOOKMARK_TITLE_TOO_LONG.text(1024)))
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

    suspend fun clickBookmark(
        account: NextcloudAccount,
        url: String
    ): Result<Unit> {
        return bookmarksRepository.clickBookmark(account, url)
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

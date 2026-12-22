package com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks

import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest
import com.desarrollodroide.nextcloudapps.model.text.InvalidInputException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import kotlinx.coroutines.flow.Flow

class ManageTagsUseCase(
    private val bookmarksRepository: BookmarksRepository
) {
    suspend fun getTags(
        account: NextcloudAccount
    ): Result<List<String>> {
        return bookmarksRepository.getTags(account)
    }
    
    fun observeTags(
        account: NextcloudAccount
    ): Flow<List<String>> {
        return bookmarksRepository.observeTags(account)
    }
    
    suspend fun deleteTag(
        account: NextcloudAccount,
        tag: String
    ): Result<Unit> {
        if (tag.isBlank()) {
            return Result.failure(InvalidInputException(UiMessage.TAG_EMPTY))
        }
        
        return bookmarksRepository.deleteTag(account, tag)
    }
    
    suspend fun renameTag(
        account: NextcloudAccount,
        oldTag: String,
        newTag: String
    ): Result<Unit> {
        // Validate tags
        if (oldTag.isBlank()) {
            return Result.failure(InvalidInputException(UiMessage.TAG_EMPTY))
        }
        
        if (newTag.isBlank()) {
            return Result.failure(InvalidInputException(UiMessage.TAG_EMPTY))
        }
        
        if (oldTag == newTag) {
            return Result.failure(InvalidInputException(UiMessage.TAG_SAME))
        }
        
        if (newTag.length > 255) {
            return Result.failure(InvalidInputException(UiMessage.TAG_TOO_LONG.text(255)))
        }
        
        return bookmarksRepository.renameTag(account, oldTag, newTag)
    }

    suspend fun addTagsToBookmark(
        account: NextcloudAccount,
        bookmarkId: Int,
        tags: List<String>
    ): Result<Bookmark> {
        if (tags.isEmpty()) {
            return Result.failure(InvalidInputException(UiMessage.TAG_EMPTY))
        }
        
        // First, get the current bookmark
        val bookmarkResult = bookmarksRepository.getBookmark(account, bookmarkId)
        if (bookmarkResult.isFailure) {
            return Result.failure(bookmarkResult.exceptionOrNull() ?: Exception("Failed to get bookmark"))
        }
        
        val bookmark = bookmarkResult.getOrNull()!!
        val currentTags = bookmark.tags.toMutableSet()
        currentTags.addAll(tags)
        
        return bookmarksRepository.updateBookmark(
            account = account,
            bookmarkId = bookmarkId,
            request = UpdateBookmarkRequest(
                tags = currentTags.toList()
            )
        )
    }
}

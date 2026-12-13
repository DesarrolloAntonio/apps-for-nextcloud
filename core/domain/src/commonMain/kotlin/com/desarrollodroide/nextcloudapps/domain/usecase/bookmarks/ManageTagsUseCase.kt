package com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks

import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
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
            return Result.failure(IllegalArgumentException("Tag cannot be empty"))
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
            return Result.failure(IllegalArgumentException("Old tag cannot be empty"))
        }
        
        if (newTag.isBlank()) {
            return Result.failure(IllegalArgumentException("New tag cannot be empty"))
        }
        
        if (oldTag == newTag) {
            return Result.failure(IllegalArgumentException("Old and new tags are the same"))
        }
        
        if (newTag.length > 255) {
            return Result.failure(IllegalArgumentException("Tag name cannot exceed 255 characters"))
        }
        
        return bookmarksRepository.renameTag(account, oldTag, newTag)
    }
    
    suspend fun getBookmarksByTag(
        account: NextcloudAccount,
        tag: String,
        limit: Int = 50
    ): Result<List<com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark>> {
        if (tag.isBlank()) {
            return Result.failure(IllegalArgumentException("Tag cannot be empty"))
        }
        
        return bookmarksRepository.getBookmarks(
            account = account,
            tags = listOf(tag),
            limit = limit
        )
    }
    
    suspend fun getBookmarksByMultipleTags(
        account: NextcloudAccount,
        tags: List<String>,
        conjunction: String = "or",
        limit: Int = 50
    ): Result<List<com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark>> {
        if (tags.isEmpty()) {
            return Result.failure(IllegalArgumentException("Tags list cannot be empty"))
        }
        
        if (conjunction != "and" && conjunction != "or") {
            return Result.failure(IllegalArgumentException("Conjunction must be 'and' or 'or'"))
        }
        
        return bookmarksRepository.getBookmarks(
            account = account,
            tags = tags,
            conjunction = conjunction,
            limit = limit
        )
    }
    
    suspend fun addTagsToBookmark(
        account: NextcloudAccount,
        bookmarkId: Int,
        tags: List<String>
    ): Result<com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark> {
        if (tags.isEmpty()) {
            return Result.failure(IllegalArgumentException("Tags list cannot be empty"))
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
            request = com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest(
                tags = currentTags.toList()
            )
        )
    }
    
    suspend fun removeTagsFromBookmark(
        account: NextcloudAccount,
        bookmarkId: Int,
        tags: List<String>
    ): Result<com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark> {
        if (tags.isEmpty()) {
            return Result.failure(IllegalArgumentException("Tags list cannot be empty"))
        }
        
        // First, get the current bookmark
        val bookmarkResult = bookmarksRepository.getBookmark(account, bookmarkId)
        if (bookmarkResult.isFailure) {
            return Result.failure(bookmarkResult.exceptionOrNull() ?: Exception("Failed to get bookmark"))
        }
        
        val bookmark = bookmarkResult.getOrNull()!!
        val currentTags = bookmark.tags.toMutableSet()
        currentTags.removeAll(tags.toSet())
        
        return bookmarksRepository.updateBookmark(
            account = account,
            bookmarkId = bookmarkId,
            request = com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest(
                tags = currentTags.toList()
            )
        )
    }
}

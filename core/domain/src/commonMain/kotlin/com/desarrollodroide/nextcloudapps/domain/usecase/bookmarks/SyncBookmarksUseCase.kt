package com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks

import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder

/**
 * Use case for synchronization operations with bookmarks
 * Useful for implementing offline support or sync with other services
 */
class SyncBookmarksUseCase(
    private val bookmarksRepository: BookmarksRepository
) {
    
    /**
     * Get hash of a folder for sync comparison
     * The hash changes when any content in the folder changes
     */
    suspend fun getFolderHash(
        account: NextcloudAccount,
        folderId: Int = -1,
        fields: List<String> = listOf("title", "url")
    ): Result<String> {
        return bookmarksRepository.getFolderHash(account, folderId, fields)
    }
    
    /**
     * Check if local data needs sync by comparing hashes
     */
    suspend fun needsSync(
        account: NextcloudAccount,
        folderId: Int = -1,
        localHash: String
    ): Boolean {
        val remoteHashResult = getFolderHash(account, folderId)
        return remoteHashResult.isSuccess && remoteHashResult.getOrNull() != localHash
    }
    
    /**
     * Sync all bookmarks from server
     */
    suspend fun syncAllBookmarks(
        account: NextcloudAccount,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): Result<SyncResult> {
        return try {
            // Get folder hierarchy
            val foldersResult = bookmarksRepository.getFolderHierarchy(account)
            if (foldersResult.isFailure) {
                return Result.failure(foldersResult.exceptionOrNull() ?: Exception("Failed to get folders"))
            }
            
            val folders = foldersResult.getOrNull() ?: emptyList()
            val allBookmarks = mutableListOf<Bookmark>()
            var totalProcessed = 0
            
            // Calculate total folders to process (including root)
            val totalFolders = folders.size + 1
            
            // Get bookmarks from root folder
            val rootBookmarksResult = bookmarksRepository.getBookmarks(
                account = account,
                folder = -1,
                limit = 1000 // Large limit to get all bookmarks
            )
            
            if (rootBookmarksResult.isSuccess) {
                allBookmarks.addAll(rootBookmarksResult.getOrNull() ?: emptyList())
            }
            
            totalProcessed++
            onProgress(totalProcessed, totalFolders)
            
            // Get bookmarks from each folder
            for (folder in folders) {
                val bookmarksResult = bookmarksRepository.getBookmarks(
                    account = account,
                    folder = folder.id,
                    limit = 1000
                )
                
                if (bookmarksResult.isSuccess) {
                    val bookmarks = bookmarksResult.getOrNull() ?: emptyList()
                    // Filter out duplicates (same bookmark can be in multiple folders)
                    val newBookmarks = bookmarks.filter { bookmark ->
                        allBookmarks.none { it.id == bookmark.id }
                    }
                    allBookmarks.addAll(newBookmarks)
                }
                
                totalProcessed++
                onProgress(totalProcessed, totalFolders)
            }
            
            Result.success(
                SyncResult(
                    bookmarks = allBookmarks,
                    folders = folders,
                    totalBookmarks = allBookmarks.size,
                    totalFolders = folders.size
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    /**
     * Export bookmarks to HTML format
     */
    suspend fun exportToHtml(
        account: NextcloudAccount
    ): Result<String> {
        return bookmarksRepository.exportBookmarks(account)
    }
    
    /**
     * Get bookmarks that have been modified after a certain date
     */
    suspend fun getModifiedBookmarks(
        account: NextcloudAccount,
        sinceTimestamp: Long
    ): Result<List<Bookmark>> {
        // Get all bookmarks and filter by modification date
        val allBookmarksResult = bookmarksRepository.getBookmarks(
            account = account,
            limit = 1000,
            sortBy = "lastmodified"
        )
        
        return if (allBookmarksResult.isSuccess) {
            val bookmarks = allBookmarksResult.getOrNull() ?: emptyList()
            val modifiedBookmarks = bookmarks.filter { bookmark ->
                (bookmark.lastmodified ?: bookmark.added) > sinceTimestamp
            }
            Result.success(modifiedBookmarks)
        } else {
            Result.failure(allBookmarksResult.exceptionOrNull() ?: Exception("Failed to get bookmarks"))
        }
    }
    
    /**
     * Get statistics about bookmarks
     */
    suspend fun getBookmarksStatistics(
        account: NextcloudAccount
    ): Result<BookmarksStatistics> {
        return try {
            val allBookmarksResult = bookmarksRepository.getBookmarks(
                account = account,
                limit = 1000
            )
            
            val tagsResult = bookmarksRepository.getTags(account)
            val foldersResult = bookmarksRepository.getFolderHierarchy(account)
            
            if (allBookmarksResult.isFailure) {
                return Result.failure(allBookmarksResult.exceptionOrNull() ?: Exception("Failed to get bookmarks"))
            }
            
            val bookmarks = allBookmarksResult.getOrNull() ?: emptyList()
            val tags = tagsResult.getOrNull() ?: emptyList()
            val folders = foldersResult.getOrNull() ?: emptyList()
            
            val statistics = BookmarksStatistics(
                totalBookmarks = bookmarks.size,
                totalFolders = folders.size,
                totalTags = tags.size,
                unavailableBookmarks = bookmarks.count { !it.available },
                archivedBookmarks = bookmarks.count { it.archivedFile != null },
                bookmarksWithoutTags = bookmarks.count { it.tags.isEmpty() },
                mostUsedTags = calculateMostUsedTags(bookmarks),
                averageClickCount = bookmarks.map { it.clickcount }.average().toInt()
            )
            
            Result.success(statistics)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    private fun calculateMostUsedTags(bookmarks: List<Bookmark>): List<TagUsage> {
        val tagCounts = mutableMapOf<String, Int>()
        
        bookmarks.forEach { bookmark ->
            bookmark.tags.forEach { tag ->
                tagCounts[tag] = (tagCounts[tag] ?: 0) + 1
            }
        }
        
        return tagCounts.map { (tag, count) ->
            TagUsage(tag = tag, count = count)
        }.sortedByDescending { it.count }.take(10)
    }
    
    data class SyncResult(
        val bookmarks: List<Bookmark>,
        val folders: List<Folder>,
        val totalBookmarks: Int,
        val totalFolders: Int
    )
    
    data class BookmarksStatistics(
        val totalBookmarks: Int,
        val totalFolders: Int,
        val totalTags: Int,
        val unavailableBookmarks: Int,
        val archivedBookmarks: Int,
        val bookmarksWithoutTags: Int,
        val mostUsedTags: List<TagUsage>,
        val averageClickCount: Int
    )
    
    data class TagUsage(
        val tag: String,
        val count: Int
    )
}

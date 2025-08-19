package com.nextcloud.apps.data.repository

import com.nextcloud.apps.model.NextcloudAccount
import kotlinx.coroutines.flow.Flow
//
//interface BookmarksRepository {
//    suspend fun getBookmarks(
//        account: NextcloudAccount,
//        page: Int = 0,
//        limit: Int = 30,
//        tags: List<String>? = null,
//        folder: Long? = null,
//        archived: Boolean? = null
//    ): Result<List<Bookmark>>
//
//    suspend fun getBookmark(
//        account: NextcloudAccount,
//        bookmarkId: Long
//    ): Result<Bookmark>
//
//    suspend fun createBookmark(
//        account: NextcloudAccount,
//        url: String,
//        title: String? = null,
//        description: String? = null,
//        tags: List<String> = emptyList(),
//        folders: List<Long> = emptyList()
//    ): Result<Bookmark>
//
//    suspend fun updateBookmark(
//        account: NextcloudAccount,
//        bookmarkId: Long,
//        request: UpdateBookmarkRequest
//    ): Result<Bookmark>
//
//    suspend fun deleteBookmark(
//        account: NextcloudAccount,
//        bookmarkId: Long
//    ): Result<Unit>
//
//    suspend fun getTags(
//        account: NextcloudAccount
//    ): Result<List<BookmarkTag>>
//
//    suspend fun getFolders(
//        account: NextcloudAccount
//    ): Result<List<BookmarkFolder>>
//
//    suspend fun createFolder(
//        account: NextcloudAccount,
//        title: String,
//        parentFolder: Long? = null
//    ): Result<BookmarkFolder>
//
//    suspend fun deleteFolder(
//        account: NextcloudAccount,
//        folderId: Long
//    ): Result<Unit>
//
//    suspend fun searchBookmarks(
//        account: NextcloudAccount,
//        query: String,
//        page: Int = 0,
//        limit: Int = 30
//    ): Result<List<Bookmark>>
//
//    suspend fun clickBookmark(
//        account: NextcloudAccount,
//        bookmarkId: Long
//    ): Result<Unit>
//
//    suspend fun importBookmarks(
//        account: NextcloudAccount,
//        html: String
//    ): Result<Unit>
//
//    suspend fun exportBookmarks(
//        account: NextcloudAccount
//    ): Result<String>
//
//    // Observable flows for real-time updates
//    fun observeBookmarks(
//        account: NextcloudAccount,
//        tags: List<String>? = null,
//        folder: Long? = null,
//        archived: Boolean? = null
//    ): Flow<List<Bookmark>>
//
//    fun observeTags(account: NextcloudAccount): Flow<List<BookmarkTag>>
//
//    fun observeFolders(account: NextcloudAccount): Flow<List<BookmarkFolder>>
//}

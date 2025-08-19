package com.desarrollodroide.nextcloudapps.data.repository

//import com.desarrollodroide.nextcloudapps.model.bookmarks.*
//import com.desarrollodroide.nextcloudapps.model.core.NextcloudAccount
//import com.desarrollodroide.nextcloudapps.network.ktor.api.NextcloudBookmarksApi
//import kotlinx.coroutines.delay
//import kotlinx.coroutines.flow.Flow
//import kotlinx.coroutines.flow.flow
//
//class BookmarksRepositoryImpl(
//    private val bookmarksApi: NextcloudBookmarksApi
//) : BookmarksRepository {
//
//    override suspend fun getBookmarks(
//        account: NextcloudAccount,
//        page: Int,
//        limit: Int,
//        tags: List<String>?,
//        folder: Long?,
//        archived: Boolean?
//    ): Result<List<Bookmark>> {
//        return bookmarksApi.getBookmarks(
//            baseUrl = account.serverUrl,
//            username = account.username,
//            password = account.appPassword,
//            page = page,
//            limit = limit,
//            tags = tags,
//            folder = folder,
//            archived = archived
//        )
//    }
//
//    override suspend fun getBookmark(
//        account: NextcloudAccount,
//        bookmarkId: Long
//    ): Result<Bookmark> {
//        return bookmarksApi.getBookmark(
//            baseUrl = account.serverUrl,
//            username = account.username,
//            password = account.appPassword,
//            bookmarkId = bookmarkId
//        )
//    }
//
//    override suspend fun createBookmark(
//        account: NextcloudAccount,
//        url: String,
//        title: String?,
//        description: String?,
//        tags: List<String>,
//        folders: List<Long>
//    ): Result<Bookmark> {
//        val request = CreateBookmarkRequest(
//            url = url,
//            title = title,
//            description = description,
//            tags = tags,
//            folders = folders
//        )
//
//        return bookmarksApi.createBookmark(
//            baseUrl = account.serverUrl,
//            username = account.username,
//            password = account.appPassword,
//            request = request
//        )
//    }
//
//    override suspend fun updateBookmark(
//        account: NextcloudAccount,
//        bookmarkId: Long,
//        request: UpdateBookmarkRequest
//    ): Result<Bookmark> {
//        return bookmarksApi.updateBookmark(
//            baseUrl = account.serverUrl,
//            username = account.username,
//            password = account.appPassword,
//            bookmarkId = bookmarkId,
//            request = request
//        )
//    }
//
//    override suspend fun deleteBookmark(
//        account: NextcloudAccount,
//        bookmarkId: Long
//    ): Result<Unit> {
//        return bookmarksApi.deleteBookmark(
//            baseUrl = account.serverUrl,
//            username = account.username,
//            password = account.appPassword,
//            bookmarkId = bookmarkId
//        )
//    }
//
//    override suspend fun getTags(
//        account: NextcloudAccount
//    ): Result<List<BookmarkTag>> {
//        return bookmarksApi.getTags(
//            baseUrl = account.serverUrl,
//            username = account.username,
//            password = account.appPassword
//        )
//    }
//
//    override suspend fun getFolders(
//        account: NextcloudAccount
//    ): Result<List<BookmarkFolder>> {
//        return bookmarksApi.getFolders(
//            baseUrl = account.serverUrl,
//            username = account.username,
//            password = account.appPassword
//        )
//    }
//
//    override suspend fun createFolder(
//        account: NextcloudAccount,
//        title: String,
//        parentFolder: Long?
//    ): Result<BookmarkFolder> {
//        return bookmarksApi.createFolder(
//            baseUrl = account.serverUrl,
//            username = account.username,
//            password = account.appPassword,
//            title = title,
//            parentFolder = parentFolder
//        )
//    }
//
//    override suspend fun deleteFolder(
//        account: NextcloudAccount,
//        folderId: Long
//    ): Result<Unit> {
//        return bookmarksApi.deleteFolder(
//            baseUrl = account.serverUrl,
//            username = account.username,
//            password = account.appPassword,
//            folderId = folderId
//        )
//    }
//
//    override suspend fun searchBookmarks(
//        account: NextcloudAccount,
//        query: String,
//        page: Int,
//        limit: Int
//    ): Result<List<Bookmark>> {
//        return bookmarksApi.searchBookmarks(
//            baseUrl = account.serverUrl,
//            username = account.username,
//            password = account.appPassword,
//            query = query,
//            page = page,
//            limit = limit
//        )
//    }
//
//    override suspend fun clickBookmark(
//        account: NextcloudAccount,
//        bookmarkId: Long
//    ): Result<Unit> {
//        return bookmarksApi.clickBookmark(
//            baseUrl = account.serverUrl,
//            username = account.username,
//            password = account.appPassword,
//            bookmarkId = bookmarkId
//        )
//    }
//
//    override suspend fun importBookmarks(
//        account: NextcloudAccount,
//        html: String
//    ): Result<Unit> {
//        return bookmarksApi.importBookmarks(
//            baseUrl = account.serverUrl,
//            username = account.username,
//            password = account.appPassword,
//            html = html
//        )
//    }
//
//    override suspend fun exportBookmarks(
//        account: NextcloudAccount
//    ): Result<String> {
//        return bookmarksApi.exportBookmarks(
//            baseUrl = account.serverUrl,
//            username = account.username,
//            password = account.appPassword
//        )
//    }
//
//    override fun observeBookmarks(
//        account: NextcloudAccount,
//        tags: List<String>?,
//        folder: Long?,
//        archived: Boolean?
//    ): Flow<List<Bookmark>> = flow {
//        while (true) {
//            getBookmarks(
//                account = account,
//                tags = tags,
//                folder = folder,
//                archived = archived,
//                limit = 100
//            ).onSuccess { bookmarks ->
//                emit(bookmarks)
//            }
//            delay(30000) // Poll every 30 seconds
//        }
//    }
//
//    override fun observeTags(account: NextcloudAccount): Flow<List<BookmarkTag>> = flow {
//        while (true) {
//            getTags(account).onSuccess { tags ->
//                emit(tags)
//            }
//            delay(60000) // Poll every minute
//        }
//    }
//
//    override fun observeFolders(account: NextcloudAccount): Flow<List<BookmarkFolder>> = flow {
//        while (true) {
//            getFolders(account).onSuccess { folders ->
//                emit(folders)
//            }
//            delay(60000) // Poll every minute
//        }
//    }
//}

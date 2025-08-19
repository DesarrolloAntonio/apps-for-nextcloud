//package com.nextcloud.apps.domain.usecase
//
//import com.nextcloud.apps.data.repository.BookmarksRepository
//import com.nextcloud.apps.model.bookmarks.Bookmark
//import com.nextcloud.apps.model.core.NextcloudAccount
//import kotlinx.coroutines.flow.Flow
//
//class GetBookmarksUseCase(
//    private val repository: BookmarksRepository
//) {
//    suspend operator fun invoke(
//        account: NextcloudAccount,
//        tags: List<String>? = null,
//        folder: Long? = null,
//        archived: Boolean? = null
//    ): Result<List<Bookmark>> {
//        return repository.getBookmarks(
//            account = account,
//            tags = tags,
//            folder = folder,
//            archived = archived
//        )
//    }
//
//    fun observeBookmarks(
//        account: NextcloudAccount,
//        tags: List<String>? = null,
//        folder: Long? = null,
//        archived: Boolean? = null
//    ): Flow<List<Bookmark>> {
//        return repository.observeBookmarks(
//            account = account,
//            tags = tags,
//            folder = folder,
//            archived = archived
//        )
//    }
//}

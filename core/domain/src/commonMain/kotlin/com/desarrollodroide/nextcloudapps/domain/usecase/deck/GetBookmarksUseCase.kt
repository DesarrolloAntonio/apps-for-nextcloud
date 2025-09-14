//package com.desarrollodroide.nextcloudapps.domain.usecase
//
//import com.desarrollodroide.nextcloudapps.data.repository.BookmarksRepository
//import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
//import com.desarrollodroide.nextcloudapps.model.core.NextcloudAccount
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

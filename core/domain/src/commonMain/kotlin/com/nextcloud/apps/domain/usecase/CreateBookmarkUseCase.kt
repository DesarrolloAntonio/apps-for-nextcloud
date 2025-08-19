//package com.nextcloud.apps.domain.usecase
//
//import com.nextcloud.apps.data.repository.BookmarksRepository
//import com.nextcloud.apps.model.bookmarks.Bookmark
//import com.nextcloud.apps.model.core.NextcloudAccount
//
//class CreateBookmarkUseCase(
//    private val repository: BookmarksRepository
//) {
//    suspend operator fun invoke(
//        account: NextcloudAccount,
//        url: String,
//        title: String? = null,
//        description: String? = null,
//        tags: List<String> = emptyList(),
//        folders: List<Long> = emptyList()
//    ): Result<Bookmark> {
//        // Validation
//        if (url.isBlank()) {
//            return Result.failure(IllegalArgumentException("URL cannot be empty"))
//        }
//
//        if (!isValidUrl(url)) {
//            return Result.failure(IllegalArgumentException("Invalid URL format"))
//        }
//
//        return repository.createBookmark(
//            account = account,
//            url = url,
//            title = title ?: extractTitleFromUrl(url),
//            description = description,
//            tags = tags,
//            folders = folders
//        )
//    }
//
//    private fun isValidUrl(url: String): Boolean {
//        return try {
//            val uri = java.net.URL(url)
//            uri.protocol in listOf("http", "https")
//        } catch (e: Exception) {
//            false
//        }
//    }
//
//    private fun extractTitleFromUrl(url: String): String {
//        return try {
//            val uri = java.net.URL(url)
//            uri.host ?: url
//        } catch (e: Exception) {
//            url
//        }
//    }
//}

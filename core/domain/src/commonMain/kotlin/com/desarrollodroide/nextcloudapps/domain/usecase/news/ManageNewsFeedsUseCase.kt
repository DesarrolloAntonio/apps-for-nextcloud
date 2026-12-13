package com.desarrollodroide.nextcloudapps.domain.usecase.news

import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import kotlinx.coroutines.flow.Flow

class ManageNewsFeedsUseCase(
    private val newsRepository: NewsRepository
) {
    suspend fun getFeeds(account: NextcloudAccount): Result<List<NewsFeed>> {
        return newsRepository.getFeeds(account)
    }

    suspend fun createFeed(
        account: NextcloudAccount,
        url: String,
        folderId: Long? = null
    ): Result<NewsFeed> {
        return newsRepository.createFeed(account, url, folderId)
    }

    suspend fun deleteFeed(account: NextcloudAccount, feedId: Long): Result<Unit> {
        return newsRepository.deleteFeed(account, feedId)
    }

    suspend fun moveFeed(
        account: NextcloudAccount,
        feedId: Long,
        folderId: Long?
    ): Result<Unit> {
        return newsRepository.moveFeed(account, feedId, folderId)
    }

    suspend fun renameFeed(
        account: NextcloudAccount,
        feedId: Long,
        feedTitle: String
    ): Result<Unit> {
        return newsRepository.renameFeed(account, feedId, feedTitle)
    }

    suspend fun markFeedRead(
        account: NextcloudAccount,
        feedId: Long,
        newestItemId: Long
    ): Result<Unit> {
        return newsRepository.markFeedRead(account, feedId, newestItemId)
    }

    fun observeFeeds(account: NextcloudAccount): Flow<List<NewsFeed>> {
        return newsRepository.observeFeeds(account)
    }
}

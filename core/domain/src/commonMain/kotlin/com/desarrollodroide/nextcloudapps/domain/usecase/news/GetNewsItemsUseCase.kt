package com.desarrollodroide.nextcloudapps.domain.usecase.news

import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.model.news.NewsItemType
import kotlinx.coroutines.flow.Flow

class GetNewsItemsUseCase(
    private val newsRepository: NewsRepository
) {
    suspend operator fun invoke(
        account: NextcloudAccount,
        type: NewsItemType = NewsItemType.ALL,
        id: Long = 0,
        batchSize: Int = -1,
        offset: Long = 0,
        getRead: Boolean = true,
        oldestFirst: Boolean = false
    ): Result<List<NewsItem>> {
        return newsRepository.getItems(
            account = account,
            batchSize = batchSize,
            offset = offset,
            type = type,
            id = id,
            getRead = getRead,
            oldestFirst = oldestFirst
        )
    }

    suspend fun getUnreadItems(account: NextcloudAccount): Result<List<NewsItem>> {
        return newsRepository.getUnreadItems(account)
    }

    suspend fun getStarredItems(account: NextcloudAccount): Result<List<NewsItem>> {
        return newsRepository.getStarredItems(account)
    }

    suspend fun getFeedItems(account: NextcloudAccount, feedId: Long): Result<List<NewsItem>> {
        return newsRepository.getItems(
            account = account,
            type = NewsItemType.FEED,
            id = feedId
        )
    }

    suspend fun getFolderItems(account: NextcloudAccount, folderId: Long): Result<List<NewsItem>> {
        return newsRepository.getItems(
            account = account,
            type = NewsItemType.FOLDER,
            id = folderId
        )
    }

    /** El artículo entero, con el cuerpo sin recortar (QA-A13-04). */

    suspend fun getFullItem(account: NextcloudAccount, itemId: Long) =

        newsRepository.getFullItem(account, itemId)


    fun observeItems(
        account: NextcloudAccount,
        type: NewsItemType = NewsItemType.ALL,
        id: Long = 0
    ): Flow<List<NewsItem>> {
        return newsRepository.observeItems(account, type, id)
    }

    fun observeUnreadItems(account: NextcloudAccount): Flow<List<NewsItem>> {
        return newsRepository.observeUnreadItems(account)
    }

    fun observeStarredItems(account: NextcloudAccount): Flow<List<NewsItem>> {
        return newsRepository.observeStarredItems(account)
    }

    fun observeStarredCount(account: NextcloudAccount): Flow<Int> {
        return newsRepository.observeStarredCount(account)
    }
}

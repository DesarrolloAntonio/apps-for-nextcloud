package com.desarrollodroide.nextcloudapps.domain.usecase.news

import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.model.news.NewsItemType
import kotlinx.coroutines.flow.Flow

class GetNewsItemsUseCase(
    private val newsRepository: NewsRepository
) {

    /** The whole article, with its untrimmed body. */
    suspend fun getFullItem(account: NextcloudAccount, itemId: Long) =
        newsRepository.getFullItem(account, itemId)

    suspend fun getStoredIds(account: NextcloudAccount, itemIds: List<Long>): Set<Long> =
        if (itemIds.isEmpty()) emptySet() else newsRepository.getStoredIds(account, itemIds)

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

    fun observeStarredCount(account: NextcloudAccount): Flow<Int> {
        return newsRepository.observeStarredCount(account)
    }
}

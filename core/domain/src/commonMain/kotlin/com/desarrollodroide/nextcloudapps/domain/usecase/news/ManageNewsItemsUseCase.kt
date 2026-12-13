package com.desarrollodroide.nextcloudapps.domain.usecase.news

import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount

class ManageNewsItemsUseCase(
    private val newsRepository: NewsRepository
) {
    suspend fun markItemRead(account: NextcloudAccount, itemId: Long): Result<Unit> {
        return newsRepository.markItemRead(account, itemId)
    }

    suspend fun markItemUnread(account: NextcloudAccount, itemId: Long): Result<Unit> {
        return newsRepository.markItemUnread(account, itemId)
    }

    suspend fun markMultipleItemsRead(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> {
        return newsRepository.markMultipleItemsRead(account, itemIds)
    }

    suspend fun markMultipleItemsUnread(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> {
        return newsRepository.markMultipleItemsUnread(account, itemIds)
    }

    suspend fun markItemStarred(account: NextcloudAccount, itemId: Long): Result<Unit> {
        return newsRepository.markItemStarred(account, itemId)
    }

    suspend fun markItemUnstarred(account: NextcloudAccount, itemId: Long): Result<Unit> {
        return newsRepository.markItemUnstarred(account, itemId)
    }

    suspend fun markMultipleItemsStarred(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> {
        return newsRepository.markMultipleItemsStarred(account, itemIds)
    }

    suspend fun markMultipleItemsUnstarred(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> {
        return newsRepository.markMultipleItemsUnstarred(account, itemIds)
    }

    suspend fun markItemsRead(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> {
        return newsRepository.markItemsRead(account, itemIds)
    }

    suspend fun markAllItemsRead(account: NextcloudAccount, newestItemId: Long): Result<Unit> {
        return newsRepository.markAllItemsRead(account, newestItemId)
    }

    suspend fun toggleItemRead(account: NextcloudAccount, itemId: Long, isCurrentlyRead: Boolean): Result<Unit> {
        return if (isCurrentlyRead) {
            markItemUnread(account, itemId)
        } else {
            markItemRead(account, itemId)
        }
    }

    suspend fun toggleItemStarred(account: NextcloudAccount, itemId: Long, isCurrentlyStarred: Boolean): Result<Unit> {
        return if (isCurrentlyStarred) {
            markItemUnstarred(account, itemId)
        } else {
            markItemStarred(account, itemId)
        }
    }
}

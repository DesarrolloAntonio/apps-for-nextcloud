package com.desarrollodroide.nextcloudapps.domain.sync

import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.Flow

class BookmarksOfflineModule(
    private val syncManager: BookmarksSyncManagerContract,
    private val repository: BookmarksRepository
) : OfflineModule {
    override val name = "bookmarks"

    override suspend fun pushPending(account: NextcloudAccount): Result<Int> = syncManager.pushPending(account)

    override fun observePendingCount(account: NextcloudAccount): Flow<Int> = syncManager.observePendingSyncCount(account)

    override suspend fun clearLocalData() {
        repository.clearLocalCache()
        // They say the titles of the bookmarks, and whoever signs in next would read them.
        syncManager.noticesShown(syncManager.notices.value)
    }
}

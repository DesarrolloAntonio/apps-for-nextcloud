package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFeedDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFolderDao
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsFeedEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.network.api.news.NewsApi
import com.desarrollodroide.nextcloudapps.network.model.response.news.NewsFeedResponseDTO

/**
 * Leaves the folders and the feeds as the server has them now. The folders go first: the feeds point at them.
 *
 * @param session the one of whoever asks for it. By default, one that nobody closes.
 */
internal suspend fun NewsApi.refreshSubscriptions(
    accountId: String,
    folderDao: NewsFolderDao,
    feedDao: NewsFeedDao,
    session: SignOutGuard.Session = SignOutGuard().begin()
): NewsFeedResponseDTO {
    val folders = getFolders().folders.map { it.toEntity(accountId) }
    session.saveIfOpen {
        folderDao.upsertFolders(folders)
        folderDao.deleteRemovedFolders(accountId, folders.map { it.id })
    }

    val response = getFeeds()
    session.saveIfOpen {
        feedDao.upsertFeeds(response.feeds.map { it.toEntity(accountId) }.inFolders(folders.map { it.id }))
        feedDao.deleteRemovedFeeds(accountId, response.feeds.map { it.id })
    }
    return response
}

/**
 * Takes to the root the feeds of folders that are not in [folderIds].
 *
 * The server hides a folder deleted on the web, but until it purges it the feeds still say they are in it. The database
 * refuses a feed of a folder that does not exist, and all of them would fail with it.
 */
internal fun List<NewsFeedEntity>.inFolders(folderIds: Collection<Long>): List<NewsFeedEntity> {
    val known = folderIds.toSet()
    return map { if (it.folderId in known) it else it.copy(folderId = null) }
}

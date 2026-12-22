package com.desarrollodroide.nextcloudapps.feature.news.viewmodel

import com.desarrollodroide.nextcloudapps.domain.usecase.news.ManageNewsFeedsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.news.ManageNewsFoldersUseCase
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.text.UiMessage

/** Changes on the feeds and their folders. What the server accepts is stored in Room, which redraws the list. */
internal class NewsSubscriptions(
    private val screen: NewsScreen,
    private val manageFeeds: ManageNewsFeedsUseCase,
    private val manageFolders: ManageNewsFoldersUseCase,
    /** The feed or the folder on screen no longer exists. */
    private val onOpenOneDeleted: () -> Unit,
    private val onFeedCreated: suspend (NextcloudAccount) -> Unit
) {
    fun createFeed(url: String, folderId: Long?) = screen.launch { account ->
        loading(UiMessage.FEED_NOT_CREATED) { manageFeeds.createFeed(account, url, folderId) }
            .onSuccess { onFeedCreated(account) }
    }

    fun deleteFeed(feedId: Long) = screen.launch { account ->
        loading(UiMessage.FEED_NOT_DELETED) {
            manageFeeds.deleteFeed(account, feedId).onSuccess {
                if (screen.state.selectedFeed?.id == feedId) {
                    screen.update { it.copy(selectedFeed = null) }
                    onOpenOneDeleted()
                }
            }
        }
    }

    fun renameFeed(feedId: Long, newTitle: String) = screen.launch { account ->
        manageFeeds.renameFeed(account, feedId, newTitle).onFailure { screen.tell(UiMessage.FEED_NOT_RENAMED, it) }
    }

    /** Moves a feed to another folder (or to the root with `folderId = null`). */
    fun moveFeed(feedId: Long, folderId: Long?) = screen.launch { account ->
        manageFeeds.moveFeed(account, feedId, folderId).onFailure { screen.tell(UiMessage.FEED_NOT_MOVED, it) }
    }

    fun createFolder(name: String) = screen.launch { account ->
        loading(UiMessage.FOLDER_NOT_CREATED) { manageFolders.createFolder(account, name) }
    }

    fun deleteFolder(folderId: Long) = screen.launch { account ->
        loading(UiMessage.FOLDER_NOT_DELETED) {
            manageFolders.deleteFolder(account, folderId).onSuccess {
                if (screen.state.selectedFolder?.id == folderId) {
                    screen.update { it.copy(selectedFolder = null) }
                    onOpenOneDeleted()
                }
            }
        }
    }

    fun renameFolder(folderId: Long, newName: String) = screen.launch { account ->
        manageFolders.renameFolder(account, folderId, newName)
            .onFailure { screen.tell(UiMessage.FOLDER_NOT_RENAMED, it) }
    }

    private suspend fun <T> loading(whatFailed: UiMessage, change: suspend () -> Result<T>): Result<T> {
        screen.update { it.copy(isLoading = true) }
        return change()
            .onFailure { screen.tell(whatFailed, it) }
            .also { screen.update { it.copy(isLoading = false) } }
    }
}

package com.desarrollodroide.nextcloudapps.feature.news.viewmodel

import com.desarrollodroide.nextcloudapps.domain.usecase.news.ManageNewsFeedsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.news.ManageNewsFoldersUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.news.ManageNewsItemsUseCase
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.text.UiMessage

/** Read and starred. The changes stay in Room, which redraws the list, until they are uploaded. */
internal class NewsArticleMarks(
    private val screen: NewsScreen,
    private val manageItems: ManageNewsItemsUseCase,
    private val manageFeeds: ManageNewsFeedsUseCase,
    private val manageFolders: ManageNewsFoldersUseCase,
    /** Uploads what is waiting now, for a change of many articles. */
    private val push: () -> Unit,
    /** Uploads it in a while, together with what comes next. */
    private val pushSoon: () -> Unit
) {
    fun toggleRead(itemId: Long, isRead: Boolean) = change(UiMessage.ARTICLE_NOT_UPDATED, pushSoon) { account ->
        manageItems.toggleItemRead(account, itemId, isRead)
    }

    fun toggleStarred(itemId: Long, isStarred: Boolean) {
        if (screen.account == null) return
        screen.update {
            it.copy(
                stickyStarredIds = when {
                    // What is unstarred stays visible while the Starred filter is open.
                    isStarred && it.currentFilter == NewsFilter.STARRED -> it.stickyStarredIds + itemId
                    // It is now genuinely starred again.
                    !isStarred -> it.stickyStarredIds - itemId
                    else -> it.stickyStarredIds
                }
            )
        }
        // The star is drawn right away, without waiting for Room. From Unread, the open article is marked read
        // and leaves the query, so Room does not emit it again: `selectedItem` would keep the old star and
        // every tap would send "star" again.
        draw(itemId, starred = !isStarred)
        change(UiMessage.ARTICLE_NOT_UPDATED, pushSoon) { account ->
            manageItems.toggleItemStarred(account, itemId, isStarred).onFailure { draw(itemId, starred = isStarred) }
        }
    }

    private fun draw(itemId: Long, starred: Boolean) = screen.update { state ->
        state.copy(
            selectedItem = state.selectedItem?.let { if (it.id == itemId) it.copy(starred = starred) else it },
            items = state.items.map { if (it.id == itemId) it.copy(starred = starred) else it }
        )
    }

    fun markAllRead(newestItemId: Long) = change(UiMessage.ARTICLES_NOT_READ, push) { account ->
        manageItems.markAllItemsRead(account, newestItemId)
    }

    fun markItemsRead(itemIds: List<Long>) {
        if (itemIds.isEmpty()) return
        change(UiMessage.ARTICLE_NOT_READ, push) { account -> manageItems.markItemsRead(account, itemIds) }
    }

    fun markFeedRead(feedId: Long, newestItemId: Long) = change(UiMessage.FEED_NOT_READ, push) { account ->
        manageFeeds.markFeedRead(account, feedId, newestItemId)
    }

    /** Marks ONE folder as read. [markAllRead] cuts by id over the whole account, with no undo. */
    fun markFolderRead(folderId: Long, newestItemId: Long) = change(UiMessage.NEWS_FOLDER_NOT_READ, push) { account ->
        manageFolders.markFolderRead(account, folderId, newestItemId)
    }

    private fun change(
        whatFailed: UiMessage,
        upload: () -> Unit,
        action: suspend (NextcloudAccount) -> Result<*>
    ) = screen.launch { account ->
        action(account)
            .onSuccess { upload() }
            .onFailure { screen.tell(whatFailed, it) }
    }
}

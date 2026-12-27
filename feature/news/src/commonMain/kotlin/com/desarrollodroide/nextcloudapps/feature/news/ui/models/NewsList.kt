package com.desarrollodroide.nextcloudapps.feature.news.ui.models

import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder
import com.desarrollodroide.nextcloudapps.model.news.NewsItem

// The rules of the list of articles and of the sidebar. The screens reach them through the members of [NewsUiState],
// which is also the only way that Swift has: this module is not exported, and a loose function does not get there.

/** How far "Mark all as read" reaches. It cannot be undone, so what is asked and what is done both come from here. */
enum class MarkAllScope {
    /** What the search has found, and nothing else. */
    SEARCH,

    /** The starred articles, and nothing else. */
    STARRED,
    FEED,
    FOLDER,

    /** Every article of the account. */
    ACCOUNT
}

/** Outside any folder, which the News API says with a null or with a 0. */
internal val NewsFeed.isLoose: Boolean get() = folderId == null || folderId == 0L

/** The feeds as the sidebar has them from top to bottom: folder by folder, and then the loose ones. */
internal fun List<NewsFeed>.inSidebarOrder(folders: List<NewsFolder>): List<NewsFeed> {
    val byFolder = groupBy { it.folderId }
    // As they come, and not sorted again: the sidebar draws them in the order that the database gives.
    return folders.flatMap { byFolder[it.id].orEmpty() } + filter { it.isLoose }
}

/**
 * Where the arrows go from the feed [openId]: to the nearest one with something to read, or null if there is none.
 *
 * @param step -1 to go up, 1 to go down.
 */
internal fun List<NewsFeed>.neighbourOf(openId: Long, step: Int): NewsFeed? {
    val stops = filter { it.unreadCount > 0 || it.id == openId }
    val open = stops.indexOfFirst { it.id == openId }
    return if (open == -1) null else stops.getOrNull(open + step)
}

/** What [filter] lets through, and the ones of [kept] although it does not. */
internal fun List<NewsItem>.passing(filter: NewsFilter, kept: Set<Long> = emptySet()): List<NewsItem> = when (filter) {
    NewsFilter.ALL -> this
    NewsFilter.UNREAD -> filter { it.unread || it.id in kept }
    NewsFilter.STARRED -> filter { it.starred || it.id in kept }
}

internal fun List<NewsItem>.inOrder(sort: NewsSortOption): List<NewsItem> = when (sort) {
    NewsSortOption.NEWEST_FIRST -> sortedByDescending { it.pubDate ?: 0L }
    NewsSortOption.OLDEST_FIRST -> sortedBy { it.pubDate ?: 0L }
}

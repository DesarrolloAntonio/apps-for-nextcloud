package com.desarrollodroide.nextcloudapps.feature.news.ui.components

import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiState
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder
import com.desarrollodroide.nextcloudapps.model.news.NewsItem

// What the previews of the module draw.

internal val previewArticle = NewsItem(
    id = 1,
    guid = "g1",
    guidHash = "h1",
    url = "https://example.org/article",
    title = "Nextcloud 33 adds one-time QR sign-in",
    author = "Editorial team",
    pubDate = 1_756_000_000L,
    body = "<p>The new flow exchanges a one-time token for an app password.</p>",
    feedId = 7,
    unread = true
)

internal val previewNews = NewsUiState(
    folders = listOf(NewsFolder(id = 1, name = "Tech"), NewsFolder(id = 2, name = "Cooking")),
    feeds = listOf(
        NewsFeed(id = 7, url = "", title = "Nextcloud Blog", added = 0, folderId = 1, unreadCount = 12),
        NewsFeed(id = 8, url = "", title = "Android Developers", added = 0, folderId = 1),
        NewsFeed(id = 9, url = "", title = "A bakery", added = 0, folderId = 2, unreadCount = 1),
        NewsFeed(id = 10, url = "", title = "A friend's blog", added = 0, unreadCount = 3)
    ),
    items = listOf(
        previewArticle,
        previewArticle.copy(id = 2, title = "What is new in Compose", feedId = 8, unread = false, starred = true),
        previewArticle.copy(id = 3, title = "Bread without kneading", author = null, feedId = 9)
    ),
    isLoading = false,
    totalUnreadCount = 16,
    totalStarredCount = 1
)

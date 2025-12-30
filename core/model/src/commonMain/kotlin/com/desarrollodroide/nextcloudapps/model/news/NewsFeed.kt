package com.desarrollodroide.nextcloudapps.model.news

import kotlinx.serialization.Serializable

@Serializable
data class NewsFeed(
    val id: Long,
    val url: String,
    val title: String,
    val faviconLink: String? = null,
    val added: Long,
    val folderId: Long? = null,
    val unreadCount: Int = 0,
    val ordering: Int = 0,
    val link: String? = null,
    val pinned: Boolean = false,
    val updateErrorCount: Int = 0,
    val lastUpdateError: String? = null
)

@Serializable
data class NewsFeedResponse(
    val feeds: List<NewsFeed>,
    val starredCount: Int = 0,
    val newestItemId: Long? = null
)

@Serializable
data class CreateNewsFeedRequest(
    val url: String,
    val folderId: Long? = null
)

@Serializable
data class MoveNewsFeedRequest(
    val folderId: Long?
)

@Serializable
data class RenameNewsFeedRequest(
    val feedTitle: String
)

@Serializable
data class MarkFeedReadRequest(
    val newestItemId: Long
)

package com.desarrollodroide.nextcloudapps.model.news

import kotlinx.serialization.Serializable

@Serializable
data class NewsItem(
    val id: Long,
    val guid: String,
    val guidHash: String,
    val url: String? = null,
    val title: String? = null,
    val author: String? = null,
    val pubDate: Long? = null,
    val body: String? = null,
    val enclosureMime: String? = null,
    val enclosureLink: String? = null,
    val mediaThumbnail: String? = null,
    val mediaDescription: String? = null,
    val feedId: Long,
    val unread: Boolean = false,
    val starred: Boolean = false,
    val lastModified: Long? = null,
    val fingerprint: String? = null,
    val rtl: Boolean = false
)

@Serializable
data class NewsItemResponse(
    val items: List<NewsItem>
)

@Serializable
data class MarkMultipleItemsRequest(
    val itemIds: List<Long>
)

@Serializable
data class MarkAllReadRequest(
    val newestItemId: Long
)

enum class NewsItemType(val value: Int) {
    FEED(0),
    FOLDER(1),
    STARRED(2),
    ALL(3)
}

package com.desarrollodroide.nextcloudapps.network.model.response.news

import kotlinx.serialization.Serializable

// Folder DTOs
@Serializable
data class NewsFolderDTO(
    val id: Long,
    val name: String
)

@Serializable
data class NewsFolderResponseDTO(
    val folders: List<NewsFolderDTO>
)

@Serializable
data class CreateNewsFolderRequestDTO(
    val name: String
)

@Serializable
data class RenameNewsFolderRequestDTO(
    val name: String
)

// Feed DTOs
@Serializable
data class NewsFeedDTO(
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
data class NewsFeedResponseDTO(
    val feeds: List<NewsFeedDTO>,
    val starredCount: Int = 0,
    val newestItemId: Long? = null
)

@Serializable
data class CreateNewsFeedRequestDTO(
    val url: String,
    val folderId: Long? = null
)

@Serializable
data class MoveNewsFeedRequestDTO(
    val folderId: Long?
)

@Serializable
data class RenameNewsFeedRequestDTO(
    val feedTitle: String
)

@Serializable
data class MarkFeedReadRequestDTO(
    val newestItemId: Long
)

// Item DTOs
@Serializable
data class NewsItemDTO(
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
data class NewsItemResponseDTO(
    val items: List<NewsItemDTO>
)

@Serializable
data class MarkMultipleItemsRequestDTO(
    val itemIds: List<Long>
)

@Serializable
data class MarkAllReadRequestDTO(
    val newestItemId: Long
)

// Status DTOs
@Serializable
data class NewsVersionDTO(
    val version: String
)

@Serializable
data class NewsStatusDTO(
    val version: String,
    val warnings: NewsWarningsDTO
)

@Serializable
data class NewsWarningsDTO(
    val improperlyConfiguredCron: Boolean = false,
    val incorrectDbCharset: Boolean = false
)

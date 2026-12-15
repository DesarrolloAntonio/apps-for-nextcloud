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

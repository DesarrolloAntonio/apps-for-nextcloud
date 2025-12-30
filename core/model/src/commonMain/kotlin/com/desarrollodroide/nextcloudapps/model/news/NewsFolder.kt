package com.desarrollodroide.nextcloudapps.model.news

import kotlinx.serialization.Serializable

@Serializable
data class NewsFolder(
    val id: Long,
    val name: String
)

@Serializable
data class NewsFolderResponse(
    val folders: List<NewsFolder>
)

@Serializable
data class CreateNewsFolderRequest(
    val name: String
)

@Serializable
data class RenameNewsFolderRequest(
    val name: String
)

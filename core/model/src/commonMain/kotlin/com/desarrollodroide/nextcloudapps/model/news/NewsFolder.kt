package com.desarrollodroide.nextcloudapps.model.news

import kotlinx.serialization.Serializable

@Serializable
data class NewsFolder(
    val id: Long,
    val name: String
)

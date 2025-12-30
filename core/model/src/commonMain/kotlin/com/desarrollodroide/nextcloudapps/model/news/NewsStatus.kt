package com.desarrollodroide.nextcloudapps.model.news

import kotlinx.serialization.Serializable

@Serializable
data class NewsVersion(
    val version: String
)

@Serializable
data class NewsStatus(
    val version: String,
    val warnings: NewsWarnings
)

@Serializable
data class NewsWarnings(
    val improperlyConfiguredCron: Boolean = false,
    val incorrectDbCharset: Boolean = false
)

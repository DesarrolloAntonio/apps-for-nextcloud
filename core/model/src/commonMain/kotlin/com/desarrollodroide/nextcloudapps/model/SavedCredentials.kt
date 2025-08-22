package com.desarrollodroide.nextcloudapps.model

import kotlinx.serialization.Serializable

@Serializable
data class SavedCredentials(
    val serverUrl: String,
    val username: String,
    val password: String,
    val rememberCredentials: Boolean = true
)

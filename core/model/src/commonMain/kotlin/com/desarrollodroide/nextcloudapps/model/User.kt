package com.desarrollodroide.nextcloudapps.model

import kotlinx.serialization.Serializable

/** Somebody to share with, as the search of the server gives them. */
@Serializable
data class User(
    val id: String,
    val username: String,
    val displayName: String,
    val email: String? = null,
    val avatarUrl: String? = null,
    /** It is a group and [username] its id. The server takes it for a person who does not exist if it is not told. */
    val isGroup: Boolean = false
)

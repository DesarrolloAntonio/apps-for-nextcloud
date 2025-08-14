package com.nextcloud.apps.model

import kotlinx.serialization.Serializable

@Serializable
data class User(
    val id: String,
    val username: String,
    val email: String? = null,
    val displayName: String? = null
)

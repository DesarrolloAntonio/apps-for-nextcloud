package com.desarrollodroide.nextcloudapps.model

/**
 * Session information for Nextcloud API calls
 */
data class SessionInfo(
    val baseUrl: String,
    val username: String,
    val appPassword: String,
    val authHeader: String
)

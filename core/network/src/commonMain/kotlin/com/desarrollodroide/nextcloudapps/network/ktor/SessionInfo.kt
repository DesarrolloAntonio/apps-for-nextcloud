package com.desarrollodroide.nextcloudapps.network.ktor

/**
 * Session information for Nextcloud API calls
 */
data class SessionInfo(
    val baseUrl: String,
    val username: String,
    val appPassword: String,
    val authHeader: String
)
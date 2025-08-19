package com.nextcloud.apps.network.ktor

/**
 * Session information for Nextcloud API calls
 */
data class SessionInfo(
    val baseUrl: String,
    val username: String,
    val appPassword: String
)
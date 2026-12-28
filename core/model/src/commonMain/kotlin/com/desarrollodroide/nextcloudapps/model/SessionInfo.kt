package com.desarrollodroide.nextcloudapps.model

/**
 * Session information for Nextcloud API calls
 */
data class SessionInfo(
    val baseUrl: String,
    val username: String,
    val appPassword: String,
    val authHeader: String,
    /** See [NextcloudAccount.userId]. */
    val userId: String? = null
) {
    /** See [NextcloudAccount.uid]. */
    val uid: String get() = userId ?: username
}

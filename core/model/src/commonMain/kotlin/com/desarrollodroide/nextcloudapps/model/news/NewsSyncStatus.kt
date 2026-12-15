package com.desarrollodroide.nextcloudapps.model.news

/**
 * An article has **two** independent pending states, not one.
 *
 * With a single status, marking as read an article that had just been starred would overwrite the pending
 * star, which would never be uploaded. Hence two enums and two columns.
 */

/** Read / unread axis. */
enum class NewsReadSyncStatus {
    SYNCED,
    PENDING_READ,
    PENDING_UNREAD
}

/** Starred / not starred axis. */
enum class NewsStarSyncStatus {
    SYNCED,
    PENDING_STAR,
    PENDING_UNSTAR
}

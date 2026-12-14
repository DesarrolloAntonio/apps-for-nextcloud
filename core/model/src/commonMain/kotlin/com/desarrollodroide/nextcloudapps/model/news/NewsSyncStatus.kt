package com.desarrollodroide.nextcloudapps.model.news

/**
 * An article has **two** independent pending states, not one.
 *
 * There used to be a single `NewsSyncStatus` enum with all five values and a single Room column.
 * Marking as read an article you had just starred set the row to `PENDING_READ` and
 * **overwrote `PENDING_STAR`**: the star was never uploaded, and on the next pull the server
 * removed it from the screen. The reverse happened too. It is not a rare case: reading and starring
 * is the normal combination in an RSS reader.
 *
 * Two axes, two enums, two columns. That way the type does not even allow the impossible state of
 * "pending read AND pending starred in the same slot".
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

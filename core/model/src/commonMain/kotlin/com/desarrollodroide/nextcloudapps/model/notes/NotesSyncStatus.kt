package com.desarrollodroide.nextcloudapps.model.notes

/**
 * Offline-first sync state of a note (mirrors Deck's SyncStatus / News' NewsSyncStatus).
 *
 * [CONFLICT] is unique to Notes: it marks a local edit the server rejected with a deferred 412
 * (the note also changed on the web or another device). The remote version is stashed on the
 * entity so the user can resolve it later, instead of silently losing either side.
 */
enum class NotesSyncStatus {
    SYNCED,
    PENDING_CREATE,
    PENDING_UPDATE,
    PENDING_DELETE,
    CONFLICT
}

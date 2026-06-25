package com.desarrollodroide.nextcloudapps.model.bookmarks

/**
 * Offline-first sync state of a bookmark / folder / tag (mirrors Deck's SyncStatus and
 * NotesSyncStatus). F3 of docs/OFFLINE_FIRST_WRITES_PLAN.md.
 */
enum class BookmarksSyncStatus {
    SYNCED,
    PENDING_CREATE,
    PENDING_UPDATE,
    PENDING_DELETE
}

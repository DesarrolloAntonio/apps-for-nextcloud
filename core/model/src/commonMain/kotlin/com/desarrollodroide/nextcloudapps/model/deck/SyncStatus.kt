package com.desarrollodroide.nextcloudapps.model.deck

enum class SyncStatus {
    SYNCED,
    PENDING_CREATE,
    PENDING_UPDATE,
    PENDING_DELETE,
    // Offline copy-card-to-board: the placeholder card waits for the server's
    // POST /cards/{id}/clone to run, then it is reconciled with the real clone.
    PENDING_CLONE
}

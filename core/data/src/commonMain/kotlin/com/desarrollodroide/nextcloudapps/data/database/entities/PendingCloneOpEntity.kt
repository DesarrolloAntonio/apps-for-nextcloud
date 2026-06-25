package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A pending "copy a card to another board/stack" operation (offline-first copy).
 *
 * Clone is a server-side operation (POST /cards/{sourceCardId}/clone): the server decides
 * which labels to re-create on the target board and which assignees (those with access) to
 * copy, so the client cannot reproduce it offline. We therefore insert an optimistic
 * placeholder card with id [tempCardId] and status PENDING_CLONE, and record the operation
 * here. When back online, DeckSyncManager replays it and reconciles [tempCardId] with the
 * real cloned card returned by the server.
 *
 * Standalone table (no foreign key) so it doesn't contaminate CardEntity; the bridge row is
 * deleted explicitly once the clone is reconciled.
 */
@Entity(tableName = "pending_clone_ops")
data class PendingCloneOpEntity(
    @PrimaryKey val tempCardId: Int,
    val sourceCardId: Int,
    val targetBoardId: Int,
    val targetStackId: Int,
    // ISO-8601 due date to set on the clone after the fact (the server clone doesn't copy it).
    val restoreDuedate: String? = null
)

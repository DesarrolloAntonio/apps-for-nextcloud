package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@Entity(
    tableName = "bookmark_tags",
    primaryKeys = ["name", "accountId"]
)
data class BookmarkTagEntity @OptIn(ExperimentalTime::class) constructor(
    val name: String,
    val accountId: String,
    val cachedAt: Long = Clock.System.now().toEpochMilliseconds(),
    // Offline-first (F3). Defaults SYNCED so rows pulled from the server are clean.
    @ColumnInfo(defaultValue = "SYNCED")
    val syncStatus: BookmarksSyncStatus = BookmarksSyncStatus.SYNCED,
    /**
     * Offline tag rename (F3.3). A tag is keyed by its [name] (the PK), so a PENDING_UPDATE row
     * keeps the NEW name as its PK (instant UI) and remembers the original server name here — the
     * drain needs it to call `renameTag(pendingOldName, name)`. Null when there is no pending
     * rename. Nullable with no default (added by BOOKMARKS_MIGRATION_2_3).
     */
    val pendingOldName: String? = null
)

package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import kotlin.time.ExperimentalTime
import kotlin.time.Clock

@Entity(tableName = "boards")
data class BoardEntity @OptIn(ExperimentalTime::class) constructor(
    @PrimaryKey 
    val id: Int,
    val title: String,
    val color: String,
    val archived: Boolean = false,
    val ownerUid: String,
    val ownerDisplayName: String?,
    val lastModified: Long, // Unix timestamp - actual last modification time
    val etag: String?,
    val shared: Int,
    val deletedAt: Int,
    val permissionRead: Boolean,
    val permissionEdit: Boolean,
    val permissionManage: Boolean,
    val permissionShare: Boolean,
    val settingsNotifyDue: String,
    val settingsCalendar: Boolean,
    /**
     * Which fields the user touched offline, separated by commas. The Deck PUT replaces the whole board, so the rest has
     * to be sent as it is on the server by then. `null` = a queued row that does not record it: it is uploaded in full.
     */
    val pendingFields: String? = null,
    val cachedAt: Long = Clock.System.now().toEpochMilliseconds(),
    val syncStatus: SyncStatus = SyncStatus.SYNCED
)

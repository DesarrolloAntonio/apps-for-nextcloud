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
    val cachedAt: Long = Clock.System.now().toEpochMilliseconds(),
    val syncStatus: SyncStatus = SyncStatus.SYNCED
)

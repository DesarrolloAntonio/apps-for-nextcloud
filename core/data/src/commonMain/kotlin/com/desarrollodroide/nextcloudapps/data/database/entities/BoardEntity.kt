package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlin.time.ExperimentalTime
import kotlin.time.Clock

@Entity(tableName = "boards")
data class BoardEntity @OptIn(ExperimentalTime::class) constructor(
    @PrimaryKey 
    val id: Int,
    val title: String,
    val color: String,
    val archived: Boolean,
    val ownerUid: String,
    val ownerDisplayName: String?,
    val lastModified: Long,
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
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val locallyModified: Long? = null
)

enum class SyncStatus {
    SYNCED,
    PENDING_CREATE,
    PENDING_UPDATE,
    PENDING_DELETE,
    CONFLICT
}

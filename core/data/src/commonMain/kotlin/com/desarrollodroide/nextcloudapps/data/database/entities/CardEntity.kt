package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@Entity(
    tableName = "cards",
    foreignKeys = [
        ForeignKey(
            entity = StackEntity::class,
            parentColumns = ["id"],
            childColumns = ["stackId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("stackId")]
)
data class CardEntity @OptIn(ExperimentalTime::class) constructor(
    @PrimaryKey 
    val id: Int,
    val stackId: Int,
    val title: String,
    val description: String?,
    val type: String,
    val order: Int,
    val archived: Boolean,
    val done: String?,
    val duedate: String?,
    val owner: String,
    val lastModified: Long,
    val createdAt: Long,
    val deletedAt: Int,
    val commentsUnread: Int,
    val attachmentCount: Int,
    val overdue: Int,
    val etag: String?,
    val cachedAt: Long = Clock.System.now().toEpochMilliseconds(),
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val locallyModified: Long? = null
)

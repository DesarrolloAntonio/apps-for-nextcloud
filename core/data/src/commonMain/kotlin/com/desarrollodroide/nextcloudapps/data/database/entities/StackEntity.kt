package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@Entity(
    tableName = "stacks",
    foreignKeys = [
        ForeignKey(
            entity = BoardEntity::class,
            parentColumns = ["id"],
            childColumns = ["boardId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("boardId")]
)
data class StackEntity @OptIn(ExperimentalTime::class) constructor(
    @PrimaryKey 
    val id: Int,
    val boardId: Int,
    val title: String,
    val order: Int,
    val etag: String?,
    val lastModified: Long, // Unix timestamp - actual last modification time
    val deletedAt: Int,
    val cachedAt: Long = Clock.System.now().toEpochMilliseconds(),
    val syncStatus: SyncStatus = SyncStatus.SYNCED
)

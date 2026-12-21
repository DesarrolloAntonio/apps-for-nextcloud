package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus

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
    indices = [Index(value = ["boardId"])]
)
data class StackEntity(
    @PrimaryKey val id: Int,
    val title: String,
    val boardId: Int,
    val deletedAt: Int = 0,
    val lastModified: Long,
    val order: Int,
    val etag: String? = null,
    /**
     * Which fields the user touched offline, separated by commas. The Deck PUT replaces the whole list, so the rest has
     * to be sent as it is on the server by then. `null` = a queued row that does not record it: it is uploaded in full.
     */
    val pendingFields: String? = null,
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val cachedAt: Long = 0
)

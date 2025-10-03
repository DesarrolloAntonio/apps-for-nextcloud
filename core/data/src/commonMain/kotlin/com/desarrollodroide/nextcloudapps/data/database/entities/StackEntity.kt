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
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val cachedAt: Long = 0
)

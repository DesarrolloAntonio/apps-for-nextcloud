package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@Entity(
    tableName = "comments",
    foreignKeys = [
        ForeignKey(
            entity = CardEntity::class,
            parentColumns = ["id"],
            childColumns = ["cardId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("cardId"), Index("syncStatus")]
)
data class CommentEntity @OptIn(ExperimentalTime::class) constructor(
    @PrimaryKey
    val id: Int,
    val cardId: Int,
    val message: String,
    val actorId: String,
    val actorType: String,
    val actorDisplayName: String,
    val creationDateTime: String,
    val replyTo: Int?,
    /** The text the server has, while an edit waits to be uploaded: it comes back if the edit is discarded. */
    val serverMessage: String? = null,
    val cachedAt: Long = Clock.System.now().toEpochMilliseconds(),
    val syncStatus: SyncStatus = SyncStatus.SYNCED
)

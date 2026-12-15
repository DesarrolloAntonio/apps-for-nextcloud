package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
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
    val color: String? = null,
    val startdate: String? = null,
    val owner: String,
    val lastModified: Long, // Unix timestamp - actual last modification time
    val createdAt: Long, // Unix timestamp in seconds
    val deletedAt: Int,
    /**
     * Which fields the user touched offline, separated by commas.
     *
     * The Deck PUT replaces the whole card, so when draining the rest has to be resent as it is on the server.
     * `null` = a queued row that does not record its fields: the local card is uploaded in full.
     */
    val pendingFields: String? = null,
    val commentsUnread: Int,
    val commentsCount: Int,
    val attachmentCount: Int,
    val overdue: Int,
    val etag: String?,
    /** Raw JSON of the link resolved by the server. See `Card.referenceData`. */
    val referenceData: String? = null,
    val cachedAt: Long = Clock.System.now().toEpochMilliseconds(), // Milliseconds
    val syncStatus: SyncStatus = SyncStatus.SYNCED
)

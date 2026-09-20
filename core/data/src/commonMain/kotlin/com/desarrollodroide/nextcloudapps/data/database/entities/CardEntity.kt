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
     * QA17-07-01: qué campos tocó el usuario sin red, separados por comas.
     *
     * El PUT de Deck reemplaza la tarjeta entera, así que al drenar hay que reenviar el resto como
     * esté en el servidor. `null` = fila de antes de esta versión: se sube la local, como siempre.
     */
    val pendingFields: String? = null,
    val commentsUnread: Int,
    val commentsCount: Int,
    val attachmentCount: Int,
    val overdue: Int,
    val etag: String?,
    /** JSON crudo del enlace resuelto por el servidor. Ver `Card.referenceData`. */
    val referenceData: String? = null,
    val cachedAt: Long = Clock.System.now().toEpochMilliseconds(), // Milliseconds
    val syncStatus: SyncStatus = SyncStatus.SYNCED
)

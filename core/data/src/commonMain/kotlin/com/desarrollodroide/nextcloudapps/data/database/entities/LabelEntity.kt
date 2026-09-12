package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@Entity(
    tableName = "labels",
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
data class LabelEntity @OptIn(ExperimentalTime::class) constructor(
    @PrimaryKey
    val id: Int,
    val boardId: Int,
    val title: String,
    val color: String,
    val etag: String?,
    val lastModified: Long,
    val cachedAt: Long = Clock.System.now().toEpochMilliseconds(),
    val syncStatus: SyncStatus = SyncStatus.SYNCED
)

@Entity(
    tableName = "card_label_cross_ref",
    primaryKeys = ["cardId", "labelId"],
    foreignKeys = [
        ForeignKey(
            entity = CardEntity::class,
            parentColumns = ["id"],
            childColumns = ["cardId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = LabelEntity::class,
            parentColumns = ["id"],
            childColumns = ["labelId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("cardId"), Index("labelId")]
)
data class CardLabelCrossRef(
    val cardId: Int,
    val labelId: Int,
    /**
     * Las etiquetas de una tarjeta ya no son sólo-online (QA-A13-05).
     *
     * `PENDING_CREATE` = puesta sin red y el servidor no la tiene todavía; `PENDING_DELETE` =
     * quitada sin red y el servidor todavía la tiene, así que la fila sigue aquí para poder mandar
     * el DELETE — quien pinte etiquetas tiene que saltársela.
     */
    @ColumnInfo(defaultValue = "SYNCED")
    val syncStatus: SyncStatus = SyncStatus.SYNCED
)

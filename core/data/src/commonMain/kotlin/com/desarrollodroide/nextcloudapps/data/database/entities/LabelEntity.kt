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
     * A card's labels are no longer online-only.
     *
     * `PENDING_CREATE` = added offline and the server does not have it yet; `PENDING_DELETE` =
     * removed offline and the server still has it, so the row stays here to be able to send the
     * DELETE — whoever draws labels must skip it.
     */
    @ColumnInfo(defaultValue = "SYNCED")
    val syncStatus: SyncStatus = SyncStatus.SYNCED
)

package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.desarrollodroide.nextcloudapps.data.database.entities.CardLabelCrossRef
import com.desarrollodroide.nextcloudapps.data.database.entities.LabelEntity
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface LabelDao {
    @Query("SELECT * FROM labels WHERE boardId = :boardId")
    fun getLabelsByBoardId(boardId: Int): Flow<List<LabelEntity>>

    @Query("SELECT * FROM labels WHERE boardId = :boardId")
    suspend fun getLabelsByBoardIdSync(boardId: Int): List<LabelEntity>

    @Query("SELECT * FROM labels WHERE boardId = :boardId AND syncStatus != 'PENDING_DELETE'")
    suspend fun getVisibleLabelsByBoardId(boardId: Int): List<LabelEntity>

    @Query("SELECT * FROM labels WHERE syncStatus IN ('PENDING_CREATE', 'PENDING_UPDATE', 'PENDING_DELETE')")
    suspend fun getPendingLabels(): List<LabelEntity>

    @Query("SELECT * FROM labels WHERE boardId = :boardId AND syncStatus IN ('PENDING_CREATE', 'PENDING_UPDATE', 'PENDING_DELETE')")
    suspend fun getPendingLabelsByBoardId(boardId: Int): List<LabelEntity>

    @Query("SELECT * FROM labels WHERE syncStatus = :syncStatus")
    fun observeLabelsBySyncStatus(syncStatus: SyncStatus): Flow<List<LabelEntity>>

    @Query("""
        SELECT labels.* FROM labels
        INNER JOIN card_label_cross_ref ON labels.id = card_label_cross_ref.labelId
        WHERE card_label_cross_ref.cardId = :cardId
    """)
    suspend fun getLabelsForCard(cardId: Int): List<LabelEntity>

    // C4 fix: @Upsert (UPDATE in place) instead of @Insert(REPLACE) (DELETE +
    // INSERT). REPLACE cascade-deleted card_label_cross_ref rows (FK onDelete
    // CASCADE), wiping card-label assignments on every board sync.
    @Upsert
    suspend fun insertLabel(label: LabelEntity)

    /**
     * Insert label only if it doesn't exist. Use this when saving card-label relationships
     * to avoid CASCADE deletes that would remove existing cross-references.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLabelIfNotExists(label: LabelEntity)

    // C4 fix: @Upsert instead of @Insert(REPLACE) — see insertLabel above.
    // This is the hot path: board sync re-inserts all labels every pass.
    @Upsert
    suspend fun insertLabels(labels: List<LabelEntity>)

    @Query("UPDATE labels SET syncStatus = :syncStatus WHERE id = :labelId")
    suspend fun updateSyncStatus(labelId: Int, syncStatus: SyncStatus)

    @Query("DELETE FROM labels WHERE boardId = :boardId")
    suspend fun deleteLabelsByBoardId(boardId: Int)

    @Query("DELETE FROM labels WHERE boardId = :boardId AND syncStatus = 'SYNCED'")
    suspend fun deleteSyncedLabelsByBoardId(boardId: Int)

    @Query("DELETE FROM labels WHERE id = :labelId")
    suspend fun deleteLabelById(labelId: Int)

    @Query("DELETE FROM card_label_cross_ref WHERE labelId = :labelId")
    suspend fun deleteCardLabelsByLabelId(labelId: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCardLabelCrossRef(crossRef: CardLabelCrossRef)

    @Query("DELETE FROM card_label_cross_ref WHERE cardId = :cardId")
    suspend fun deleteCardLabelsByCardId(cardId: Int)

    /**
     * Atomically replaces a card's label relations (M6): the delete and the
     * re-inserts run in ONE transaction, so a failure mid-way can no longer
     * leave the card with zero labels in cache.
     */
    @Transaction
    suspend fun replaceCardLabelRelations(
        cardId: Int,
        labels: List<LabelEntity>,
        refs: List<CardLabelCrossRef>
    ) {
        deleteCardLabelsByCardId(cardId)
        labels.forEach { insertLabelIfNotExists(it) }
        refs.forEach { insertCardLabelCrossRef(it) }
    }

    @Query("SELECT * FROM card_label_cross_ref WHERE labelId = :labelId")
    suspend fun getCardLabelCrossRefsByLabelId(labelId: Int): List<CardLabelCrossRef>

    @Query("DELETE FROM card_label_cross_ref WHERE cardId = :cardId AND labelId = :labelId")
    suspend fun deleteCardLabel(cardId: Int, labelId: Int)

    @Query("SELECT * FROM card_label_cross_ref")
    fun observeCardLabelCrossRefs(): Flow<List<CardLabelCrossRef>>

    @Query("DELETE FROM labels")
    suspend fun deleteAllLabels()
}

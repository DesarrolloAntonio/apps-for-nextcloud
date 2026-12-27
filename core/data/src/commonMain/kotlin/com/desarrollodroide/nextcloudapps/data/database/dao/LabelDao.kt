package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.desarrollodroide.nextcloudapps.data.database.entities.CardLabelCrossRef
import com.desarrollodroide.nextcloudapps.data.database.entities.LabelEntity
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import kotlinx.coroutines.flow.Flow

/** A label, and one of the cards that have it. */
data class LabelOnCard(val cardId: Int, @Embedded val label: LabelEntity)

@Dao
interface LabelDao {

    @Query("SELECT * FROM labels WHERE id = :labelId")
    suspend fun getLabelById(labelId: Int): LabelEntity?

    @Query("SELECT * FROM labels WHERE boardId = :boardId")
    suspend fun getLabelsByBoardIdSync(boardId: Int): List<LabelEntity>

    @Query("SELECT * FROM labels WHERE boardId = :boardId AND syncStatus != 'PENDING_DELETE'")
    suspend fun getVisibleLabelsByBoardId(boardId: Int): List<LabelEntity>

    @Query("SELECT * FROM labels WHERE syncStatus IN ('PENDING_CREATE', 'PENDING_UPDATE', 'PENDING_DELETE')")
    suspend fun getPendingLabels(): List<LabelEntity>

    @Query("SELECT * FROM labels WHERE syncStatus = :syncStatus")
    fun observeLabelsBySyncStatus(syncStatus: SyncStatus): Flow<List<LabelEntity>>

    @Query("""
        SELECT labels.* FROM labels
        INNER JOIN card_label_cross_ref ON labels.id = card_label_cross_ref.labelId
        WHERE card_label_cross_ref.cardId = :cardId
    """)
    suspend fun getLabelsForCard(cardId: Int): List<LabelEntity>

    /**
     * The labels of the card AS the user sees them: one removed offline is still in the table (it is
     * needed to send the DELETE when the connection is back) but it is not drawn.
     */
    @Query("""
        SELECT labels.* FROM labels
        INNER JOIN card_label_cross_ref ON labels.id = card_label_cross_ref.labelId
        WHERE card_label_cross_ref.cardId = :cardId
          AND card_label_cross_ref.syncStatus != 'PENDING_DELETE'
    """)
    suspend fun getVisibleLabelsForCard(cardId: Int): List<LabelEntity>

    /**
     * The same for all the cards of a board, and without the labels that have been deleted.
     *
     * By the board of the card and not by the one of the label: a card that has just been moved can have one of
     * another.
     */
    @Query("""
        SELECT card_label_cross_ref.cardId, labels.* FROM labels
        INNER JOIN card_label_cross_ref ON labels.id = card_label_cross_ref.labelId
        INNER JOIN cards ON cards.id = card_label_cross_ref.cardId
        INNER JOIN stacks ON stacks.id = cards.stackId
        WHERE stacks.boardId = :boardId
          AND card_label_cross_ref.syncStatus != 'PENDING_DELETE' AND labels.syncStatus != 'PENDING_DELETE'
        ORDER BY labels.id
    """)
    suspend fun getVisibleLabelsOnCards(boardId: Int): List<LabelOnCard>

    // @Upsert (UPDATE in place) and not @Insert(REPLACE), which is a DELETE + INSERT: the CASCADE of
    // card_label_cross_ref would take the label off every card.
    @Upsert
    suspend fun insertLabel(label: LabelEntity)

    /**
     * Insert label only if it doesn't exist. Use this when saving card-label relationships
     * to avoid CASCADE deletes that would remove existing cross-references.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLabelIfNotExists(label: LabelEntity)

    // @Upsert instead of @Insert(REPLACE) — see insertLabel above.
    // This is the hot path: board sync re-inserts all labels every pass.
    @Upsert
    suspend fun insertLabels(labels: List<LabelEntity>)

    @Query("UPDATE labels SET syncStatus = :syncStatus WHERE id = :labelId")
    suspend fun updateSyncStatus(labelId: Int, syncStatus: SyncStatus)

    /**
     * Prunes the labels the server no longer has, leaving the queued ones.
     *
     * Only those: `card_label_cross_ref` hangs from this table with CASCADE, so deleting a label that is
     * going to be inserted again would take it off every card.
     */
    @Query("DELETE FROM labels WHERE boardId = :boardId AND syncStatus = 'SYNCED' AND id NOT IN (:serverIds)")
    suspend fun deleteLabelsRemovedOnServer(boardId: Int, serverIds: List<Int>)

    @Query("SELECT * FROM labels")
    suspend fun getAllLabels(): List<LabelEntity>

    @Query("DELETE FROM labels WHERE id = :labelId")
    suspend fun deleteLabelById(labelId: Int)

    /**
     * Moves the relations of a temporary card to its real id.
     *
     * The rows hang from `cardId` with `onDelete = CASCADE`, so deleting the temporary card would
     * take the labels set offline with it. Same as `CommentDao.reassignCardId`.
     */
    @Query("UPDATE OR REPLACE card_label_cross_ref SET cardId = :newId WHERE cardId = :oldId")
    suspend fun reassignCardId(oldId: Int, newId: Int)

    @Query("DELETE FROM card_label_cross_ref WHERE labelId = :labelId")
    suspend fun deleteCardLabelsByLabelId(labelId: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCardLabelCrossRef(crossRef: CardLabelCrossRef)

    /**
     * To dump what the server says WITHOUT overwriting what is queued: if the row already exists it is
     * left as it is, which may be `PENDING_DELETE`. With REPLACE, refreshing the board would
     * undo the label the user had just removed offline.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCardLabelCrossRefIfAbsent(crossRef: CardLabelCrossRef)

    /** The relations of all the cards of a board, whatever their state. */
    @Query("""
        SELECT card_label_cross_ref.* FROM card_label_cross_ref
        INNER JOIN cards ON cards.id = card_label_cross_ref.cardId
        INNER JOIN stacks ON stacks.id = cards.stackId
        WHERE stacks.boardId = :boardId
    """)
    suspend fun getCardLabelCrossRefsByBoardId(boardId: Int): List<CardLabelCrossRef>

    @Query("SELECT * FROM card_label_cross_ref WHERE cardId = :cardId AND labelId = :labelId")
    suspend fun getCardLabelCrossRef(cardId: Int, labelId: Int): CardLabelCrossRef?

    @Query("UPDATE card_label_cross_ref SET syncStatus = :syncStatus WHERE cardId = :cardId AND labelId = :labelId")
    suspend fun updateCardLabelSyncStatus(cardId: Int, labelId: Int, syncStatus: SyncStatus)

    @Query("SELECT * FROM card_label_cross_ref WHERE syncStatus = :syncStatus")
    suspend fun getCardLabelsBySyncStatus(syncStatus: SyncStatus): List<CardLabelCrossRef>

    @Query("SELECT * FROM card_label_cross_ref WHERE syncStatus = :syncStatus")
    fun observeCardLabelsBySyncStatus(syncStatus: SyncStatus): Flow<List<CardLabelCrossRef>>

    /**
     * Prunes the labels of a card the server no longer has, keeping the queued ones.
     */
    @Query("DELETE FROM card_label_cross_ref WHERE cardId = :cardId AND syncStatus = :syncStatus")
    suspend fun deleteSyncedCardLabelsForCard(cardId: Int, syncStatus: SyncStatus = SyncStatus.SYNCED)

    /**
     * Replaces a card's label relations in ONE transaction, so a failure mid-way cannot leave the card
     * with no labels in cache.
     */
    @Transaction
    suspend fun replaceCardLabelRelations(
        cardId: Int,
        labels: List<LabelEntity>,
        refs: List<CardLabelCrossRef>
    ) {
        // Only SYNCED rows are pruned and inserts use IGNORE, so what the user has queued survives a
        // board refresh.
        deleteSyncedCardLabelsForCard(cardId)
        labels.forEach { insertLabelIfNotExists(it) }
        refs.forEach { insertCardLabelCrossRefIfAbsent(it) }
    }

    @Query("SELECT * FROM card_label_cross_ref WHERE labelId = :labelId")
    suspend fun getCardLabelCrossRefsByLabelId(labelId: Int): List<CardLabelCrossRef>

    @Query("DELETE FROM card_label_cross_ref WHERE cardId = :cardId AND labelId = :labelId")
    suspend fun deleteCardLabel(cardId: Int, labelId: Int)

    @Query("DELETE FROM labels")
    suspend fun deleteAllLabels()

    /** The labels of a board created offline, when it gets its real id. */
    @Query("UPDATE labels SET boardId = :newBoardId WHERE boardId = :oldBoardId")
    suspend fun reassignBoardId(oldBoardId: Int, newBoardId: Int)
}

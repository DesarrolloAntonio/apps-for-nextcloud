package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.desarrollodroide.nextcloudapps.data.database.entities.CardEntity
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface CardDao {
    @Query("SELECT * FROM cards WHERE id = :cardId")
    suspend fun getCardById(cardId: Int): CardEntity?
    
    @Query("SELECT * FROM cards WHERE stackId = :stackId ORDER BY `order` ASC, (id < 0) ASC, abs(id) ASC")
    suspend fun getCardsByStackId(stackId: Int): List<CardEntity>

    /**
     * The cards of a stack that are DRAWN on the board.
     *
     * It also filters `deletedAt` because some Deck versions return trashed cards here, and the ones
     * already cached stay in the local database.
     */
    @Query(
        "SELECT * FROM cards WHERE stackId = :stackId AND syncStatus != :excludeStatus " +
            "AND deletedAt = 0 ORDER BY `order` ASC, (id < 0) ASC, abs(id) ASC"
    )
    suspend fun getVisibleCardsByStackId(
        stackId: Int,
        excludeStatus: SyncStatus = SyncStatus.PENDING_DELETE
    ): List<CardEntity>

    /** The ones of all the lists of a board: see [getVisibleCardsByStackId]. */
    @Query(
        "SELECT cards.* FROM cards INNER JOIN stacks ON cards.stackId = stacks.id WHERE stacks.boardId = :boardId " +
            "AND cards.syncStatus != 'PENDING_DELETE' AND cards.deletedAt = 0 " +
            "ORDER BY cards.`order` ASC, (cards.id < 0) ASC, abs(cards.id) ASC"
    )
    suspend fun getVisibleCardsByBoardId(boardId: Int): List<CardEntity>
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCard(card: CardEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCardIfNotExists(card: CardEntity): Long

    @Update
    suspend fun updateCard(card: CardEntity)

    @Query("DELETE FROM cards WHERE id = :cardId")
    suspend fun deleteCardById(cardId: Int)
    
    @Query("SELECT * FROM cards WHERE syncStatus = :status")
    suspend fun getCardsBySyncStatus(status: SyncStatus): List<CardEntity>
    
    @Query("SELECT * FROM cards WHERE syncStatus = :status")
    fun observeCardsBySyncStatus(status: SyncStatus): Flow<List<CardEntity>>

    @Query("SELECT COUNT(*) FROM cards WHERE syncStatus = 'PENDING_CREATE'")
    suspend fun getPendingCreateCardsCount(): Int

    @Query("SELECT COUNT(*) FROM cards WHERE syncStatus = 'PENDING_UPDATE'")
    suspend fun getPendingUpdateCardsCount(): Int

    @Query("SELECT COUNT(*) FROM cards WHERE syncStatus = 'PENDING_DELETE'")
    suspend fun getPendingDeleteCardsCount(): Int

    /**
     * Cards the user can SEE, for aggregate views such as "Upcoming".
     *
     * `observeAllCards`, on the other hand, returns every row, including those waiting for their delete
     * to be confirmed: the sync drain does need to see everything.
     */
    @Query("SELECT * FROM cards WHERE syncStatus != 'PENDING_DELETE' AND deletedAt = 0")
    fun observeVisibleCards(): Flow<List<CardEntity>>

    @Query("SELECT * FROM cards ORDER BY duedate ASC")
    fun observeAllCards(): Flow<List<CardEntity>>

    @Query("SELECT * FROM cards")
    suspend fun getAllCards(): List<CardEntity>
}

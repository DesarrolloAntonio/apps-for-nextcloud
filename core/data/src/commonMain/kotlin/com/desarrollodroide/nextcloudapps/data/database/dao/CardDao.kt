package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Delete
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
     * It also filters `deletedAt` because the server does not always do it: `findAllByStack` returned
     * trashed cards and was only fixed in the old Deck branches (1.14.11 / 1.15.10, PR 8046/8047);
     * 1.17/1.18 are fine because the board view uses another query. And even if the server stops
     * sending them, the ones already cached stay in the local database: a server update does not
     * delete rows from here.
     */
    @Query(
        "SELECT * FROM cards WHERE stackId = :stackId AND syncStatus != :excludeStatus " +
            "AND deletedAt = 0 ORDER BY `order` ASC, (id < 0) ASC, abs(id) ASC"
    )
    suspend fun getVisibleCardsByStackId(
        stackId: Int,
        excludeStatus: SyncStatus = SyncStatus.PENDING_DELETE
    ): List<CardEntity>

    @Query("SELECT cards.* FROM cards INNER JOIN stacks ON cards.stackId = stacks.id WHERE stacks.boardId = :boardId")
    fun observeCardsByBoardId(boardId: Int): Flow<List<CardEntity>>
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCard(card: CardEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCardIfNotExists(card: CardEntity): Long

    @Update
    suspend fun updateCard(card: CardEntity)
    
    @Delete
    suspend fun deleteCard(card: CardEntity)
    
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
     * `observeAllCards` returns literally every row, including those waiting for their delete to be
     * confirmed on the server. The upcoming cards screen listed them: you deleted one without
     * coverage, it was still there, and tapping it led to a card that no longer exists.
     * `observeAllCards` stays as it is because the sync drain does need to see everything.
     */
    @Query("SELECT * FROM cards WHERE syncStatus != 'PENDING_DELETE' AND deletedAt = 0")
    fun observeVisibleCards(): Flow<List<CardEntity>>

    @Query("SELECT * FROM cards WHERE syncStatus != 'PENDING_DELETE' AND deletedAt = 0")
    suspend fun getVisibleCards(): List<CardEntity>

    @Query(
        "SELECT * FROM cards WHERE duedate IS NOT NULL AND duedate != '' " +
            "AND deletedAt = 0 ORDER BY duedate ASC"
    )
    fun observeCardsWithDueDate(): Flow<List<CardEntity>>

    @Query("SELECT * FROM cards WHERE duedate IS NOT NULL AND duedate != '' AND deletedAt = 0")
    suspend fun getCardsWithDueDate(): List<CardEntity>

    @Query("SELECT * FROM cards ORDER BY duedate ASC")
    fun observeAllCards(): Flow<List<CardEntity>>

    @Query("SELECT * FROM cards")
    suspend fun getAllCards(): List<CardEntity>
}

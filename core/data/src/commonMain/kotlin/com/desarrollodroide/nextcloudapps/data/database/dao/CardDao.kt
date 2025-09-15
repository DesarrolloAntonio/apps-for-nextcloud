package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.desarrollodroide.nextcloudapps.data.database.entities.CardEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.SyncStatus
import com.desarrollodroide.nextcloudapps.data.database.entities.relations.CardWithDetails
import kotlinx.coroutines.flow.Flow

@Dao
interface CardDao {
    @Query("SELECT * FROM cards WHERE stackId = :stackId AND archived = 0 AND syncStatus != 'PENDING_DELETE' ORDER BY `order` ASC")
    fun getCardsByStackId(stackId: Int): Flow<List<CardEntity>>
    
    @Query("SELECT * FROM cards WHERE stackId = :stackId AND syncStatus != 'PENDING_DELETE' ORDER BY `order` ASC")
    fun getAllCardsByStackId(stackId: Int): Flow<List<CardEntity>>
    
    @Query("SELECT * FROM cards WHERE id = :cardId")
    suspend fun getCardById(cardId: Int): CardEntity?
    
    @Transaction
    @Query("SELECT * FROM cards WHERE id = :cardId")
    fun observeCardWithDetails(cardId: Int): Flow<CardWithDetails?>
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCard(card: CardEntity)
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCards(cards: List<CardEntity>)
    
    @Update
    suspend fun updateCard(card: CardEntity)
    
    @Delete
    suspend fun deleteCard(card: CardEntity)
    
    @Query("DELETE FROM cards WHERE id = :cardId")
    suspend fun deleteCardById(cardId: Int)
    
    @Query("DELETE FROM cards WHERE stackId = :stackId")
    suspend fun deleteCardsByStackId(stackId: Int)
    
    @Query("SELECT * FROM cards WHERE syncStatus = :status")
    suspend fun getCardsBySyncStatus(status: SyncStatus): List<CardEntity>
    
    @Query("UPDATE cards SET syncStatus = :status, locallyModified = :timestamp WHERE id = :cardId")
    suspend fun markAsModified(cardId: Int, status: SyncStatus, timestamp: Long)
    
    @Query("SELECT * FROM cards WHERE title LIKE '%' || :query || '%' OR description LIKE '%' || :query || '%'")
    fun searchCards(query: String): Flow<List<CardEntity>>
}

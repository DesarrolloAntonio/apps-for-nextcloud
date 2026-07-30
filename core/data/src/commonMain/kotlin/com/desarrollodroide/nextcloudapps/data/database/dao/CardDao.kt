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
    
    @Query("SELECT * FROM cards WHERE stackId = :stackId ORDER BY `order` ASC")
    suspend fun getCardsByStackId(stackId: Int): List<CardEntity>

    @Query("SELECT * FROM cards WHERE stackId = :stackId AND syncStatus != :excludeStatus ORDER BY `order` ASC")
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
     * COMMON-14: tarjetas que el usuario puede VER, para las vistas agregadas tipo «Próximas».
     *
     * `observeAllCards` devuelve literalmente todas las filas, incluidas las que están esperando a
     * que se confirme su borrado en el servidor. La pantalla de próximas tarjetas las listaba: las
     * borrabas sin cobertura, seguían ahí, y tocarlas llevaba a una tarjeta que ya no existe.
     * `observeAllCards` se queda como está porque el drenaje de sincronización sí necesita verlo
     * todo (`DATA-20`).
     */
    @Query("SELECT * FROM cards WHERE syncStatus != 'PENDING_DELETE' AND deletedAt = 0")
    fun observeVisibleCards(): Flow<List<CardEntity>>

    @Query("SELECT * FROM cards WHERE syncStatus != 'PENDING_DELETE' AND deletedAt = 0")
    suspend fun getVisibleCards(): List<CardEntity>

    @Query("SELECT * FROM cards WHERE duedate IS NOT NULL AND duedate != '' ORDER BY duedate ASC")
    fun observeCardsWithDueDate(): Flow<List<CardEntity>>

    @Query("SELECT * FROM cards WHERE duedate IS NOT NULL AND duedate != ''")
    suspend fun getCardsWithDueDate(): List<CardEntity>

    @Query("SELECT * FROM cards ORDER BY duedate ASC")
    fun observeAllCards(): Flow<List<CardEntity>>

    @Query("SELECT * FROM cards")
    suspend fun getAllCards(): List<CardEntity>
}

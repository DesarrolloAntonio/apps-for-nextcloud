package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface StackDao {
    @Query("SELECT * FROM stacks WHERE boardId = :boardId AND deletedAt = 0 ORDER BY `order` ASC")
    fun observeStacksByBoardId(boardId: Int): Flow<List<StackEntity>>
    
    @Query("SELECT * FROM stacks WHERE boardId = :boardId AND deletedAt = 0 ORDER BY `order` ASC")
    suspend fun getStacksByBoardId(boardId: Int): List<StackEntity>
    
    @Query("SELECT * FROM stacks WHERE id = :stackId")
    suspend fun getStackById(stackId: Int): StackEntity?
    
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertStackIfNotExists(stack: StackEntity): Long

    @androidx.room.Update
    suspend fun updateStack(stack: StackEntity)
    
    @Delete
    suspend fun deleteStack(stack: StackEntity)
    
    @Query("DELETE FROM stacks WHERE boardId = :boardId")
    suspend fun deleteStacksByBoardId(boardId: Int)
    
    @Query("DELETE FROM stacks WHERE id = :stackId")
    suspend fun deleteStackById(stackId: Int)
    
    @Query("SELECT * FROM stacks WHERE syncStatus = :status")
    suspend fun getStacksBySyncStatus(status: SyncStatus): List<StackEntity>
    
    @Query("SELECT * FROM stacks WHERE syncStatus = :status")
    fun observeStacksBySyncStatus(status: SyncStatus): Flow<List<StackEntity>>
    
    @Query("UPDATE stacks SET syncStatus = :status WHERE id = :stackId")
    suspend fun updateSyncStatus(stackId: Int, status: SyncStatus)

    /**
     * Deshace un borrado local de la lista (QA-A5-02, misma forma que en tableros).
     *
     * Descartar un «Delete stack» pendiente sólo cambiaba `syncStatus`, y como las consultas
     * filtran `deletedAt = 0` la lista seguía escondida hasta que el siguiente sync del tablero la
     * repusiera desde el servidor.
     */
    @Query("UPDATE stacks SET syncStatus = 'SYNCED', deletedAt = 0 WHERE id = :stackId")
    suspend fun undoLocalDelete(stackId: Int)

    /** Ver `BoardDao.discardLocalUpdate`. */
    @Query("UPDATE stacks SET syncStatus = 'SYNCED', lastModified = 0 WHERE id = :stackId")
    suspend fun discardLocalUpdate(stackId: Int)

    @Query("SELECT COUNT(*) FROM stacks WHERE syncStatus = 'PENDING_CREATE' AND boardId = :boardId")
    suspend fun getPendingCreateStacksCount(boardId: Int): Int

    @Query("SELECT COUNT(*) FROM stacks WHERE syncStatus = 'PENDING_UPDATE' AND boardId = :boardId")
    suspend fun getPendingUpdateStacksCount(boardId: Int): Int

    @Query("SELECT COUNT(*) FROM stacks WHERE syncStatus = 'PENDING_DELETE' AND boardId = :boardId")
    suspend fun getPendingDeleteStacksCount(boardId: Int): Int

    @Query("SELECT COUNT(*) FROM stacks WHERE syncStatus = 'PENDING_CREATE'")
    suspend fun getTotalPendingCreateStacksCount(): Int

    @Query("SELECT COUNT(*) FROM stacks WHERE syncStatus = 'PENDING_UPDATE'")
    suspend fun getTotalPendingUpdateStacksCount(): Int

    @Query("SELECT COUNT(*) FROM stacks WHERE syncStatus = 'PENDING_DELETE'")
    suspend fun getTotalPendingDeleteStacksCount(): Int
}

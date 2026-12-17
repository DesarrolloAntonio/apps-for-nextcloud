package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface StackDao {
    @Query("SELECT * FROM stacks WHERE boardId = :boardId AND deletedAt = 0 ORDER BY `order` ASC")
    fun observeStacksByBoardId(boardId: Int): Flow<List<StackEntity>>
    
    @Query("SELECT * FROM stacks WHERE boardId = :boardId AND deletedAt = 0 ORDER BY `order` ASC")
    suspend fun getStacksByBoardId(boardId: Int): List<StackEntity>
    
    @Query("SELECT id FROM stacks")
    suspend fun getAllStackIds(): List<Int>

    @Query("SELECT * FROM stacks WHERE id = :stackId")
    suspend fun getStackById(stackId: Int): StackEntity?
    
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertStackIfNotExists(stack: StackEntity): Long

    @Update
    suspend fun updateStack(stack: StackEntity)

    @Query("DELETE FROM stacks WHERE id = :stackId")
    suspend fun deleteStackById(stackId: Int)
    
    @Query("SELECT * FROM stacks WHERE syncStatus = :status")
    suspend fun getStacksBySyncStatus(status: SyncStatus): List<StackEntity>
    
    @Query("SELECT * FROM stacks WHERE syncStatus = :status")
    fun observeStacksBySyncStatus(status: SyncStatus): Flow<List<StackEntity>>
    
    @Query("UPDATE stacks SET syncStatus = :status WHERE id = :stackId")
    suspend fun updateSyncStatus(stackId: Int, status: SyncStatus)

    /**
     * Undoes a local delete of the list (same shape as for boards).
     *
     * Clearing only `syncStatus` is not enough: the queries filter `deletedAt = 0`.
     */
    @Query("UPDATE stacks SET syncStatus = 'SYNCED', deletedAt = 0 WHERE id = :stackId")
    suspend fun undoLocalDelete(stackId: Int)

    /** See `BoardDao.discardLocalUpdate`. */
    @Query("UPDATE stacks SET syncStatus = 'SYNCED', lastModified = 0 WHERE id = :stackId")
    suspend fun discardLocalUpdate(stackId: Int)
}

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
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStack(stack: StackEntity)
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStacks(stacks: List<StackEntity>)
    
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
}

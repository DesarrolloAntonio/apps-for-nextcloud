package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.SyncStatus
import com.desarrollodroide.nextcloudapps.data.database.entities.relations.StackWithCards
import kotlinx.coroutines.flow.Flow

@Dao
interface StackDao {
    @Query("SELECT * FROM stacks WHERE boardId = :boardId AND syncStatus != 'PENDING_DELETE' ORDER BY `order` ASC")
    fun getStacksByBoardId(boardId: Int): Flow<List<StackEntity>>
    
    @Transaction
    @Query("SELECT * FROM stacks WHERE boardId = :boardId AND syncStatus != 'PENDING_DELETE' ORDER BY `order` ASC")
    fun getStacksWithCardsByBoardId(boardId: Int): Flow<List<StackWithCards>>
    
    @Query("SELECT * FROM stacks WHERE id = :stackId")
    suspend fun getStackById(stackId: Int): StackEntity?
    
    @Transaction
    @Query("SELECT * FROM stacks WHERE id = :stackId")
    fun observeStackWithCards(stackId: Int): Flow<StackWithCards?>
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStack(stack: StackEntity)
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStacks(stacks: List<StackEntity>)
    
    @Update
    suspend fun updateStack(stack: StackEntity)
    
    @Delete
    suspend fun deleteStack(stack: StackEntity)
    
    @Query("DELETE FROM stacks WHERE boardId = :boardId")
    suspend fun deleteStacksByBoardId(boardId: Int)
    
    @Query("SELECT * FROM stacks WHERE syncStatus = :status")
    suspend fun getStacksBySyncStatus(status: SyncStatus): List<StackEntity>
    
    @Query("UPDATE stacks SET syncStatus = :status, locallyModified = :timestamp WHERE id = :stackId")
    suspend fun markAsModified(stackId: Int, status: SyncStatus, timestamp: Long)
}

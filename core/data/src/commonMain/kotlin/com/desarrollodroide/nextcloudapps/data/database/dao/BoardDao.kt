package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.desarrollodroide.nextcloudapps.data.database.entities.BoardEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.SyncStatus
import com.desarrollodroide.nextcloudapps.data.database.entities.relations.BoardWithStacks
import kotlinx.coroutines.flow.Flow

@Dao
interface BoardDao {
    @Query("SELECT * FROM boards WHERE archived = 0 AND syncStatus != 'PENDING_DELETE' ORDER BY lastModified DESC")
    fun getAllActiveBoards(): Flow<List<BoardEntity>>
    
    @Query("SELECT * FROM boards WHERE syncStatus != 'PENDING_DELETE' ORDER BY lastModified DESC")
    fun getAllBoards(): Flow<List<BoardEntity>>
    
    @Query("SELECT * FROM boards WHERE archived = 1 AND syncStatus != 'PENDING_DELETE' ORDER BY lastModified DESC")
    fun getArchivedBoards(): Flow<List<BoardEntity>>
    
    @Query("SELECT * FROM boards WHERE id = :boardId")
    suspend fun getBoardById(boardId: Int): BoardEntity?
    
    @Query("SELECT * FROM boards WHERE id = :boardId")
    fun observeBoard(boardId: Int): Flow<BoardEntity?>
    
    @Transaction
    @Query("SELECT * FROM boards WHERE id = :boardId")
    fun observeBoardWithStacks(boardId: Int): Flow<BoardWithStacks?>
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBoard(board: BoardEntity)
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBoards(boards: List<BoardEntity>)
    
    @Update
    suspend fun updateBoard(board: BoardEntity)
    
    @Delete
    suspend fun deleteBoard(board: BoardEntity)
    
    @Query("DELETE FROM boards WHERE id = :boardId")
    suspend fun deleteBoardById(boardId: Int)
    
    @Query("DELETE FROM boards")
    suspend fun deleteAllBoards()
    
    @Query("SELECT * FROM boards WHERE syncStatus = :status")
    suspend fun getBoardsBySyncStatus(status: SyncStatus): List<BoardEntity>
    
    @Query("UPDATE boards SET syncStatus = :status WHERE id = :boardId")
    suspend fun updateSyncStatus(boardId: Int, status: SyncStatus)
    
    @Query("SELECT COUNT(*) FROM boards")
    suspend fun getBoardCount(): Int
    
    @Query("UPDATE boards SET syncStatus = :status, locallyModified = :timestamp WHERE id = :boardId")
    suspend fun markAsModified(boardId: Int, status: SyncStatus, timestamp: Long)
}

package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.desarrollodroide.nextcloudapps.data.database.entities.BoardEntity
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.data.database.entities.relations.BoardWithAcl
import kotlinx.coroutines.flow.Flow

@Dao
interface BoardDao {

    @Transaction
    @Query("SELECT * FROM boards WHERE syncStatus != 'PENDING_DELETE' AND deletedAt = 0 ORDER BY lastModified DESC")
    fun observeBoardsWithAcl(): Flow<List<BoardWithAcl>>
    
    @Query("SELECT * FROM boards WHERE id = :boardId AND deletedAt = 0")
    suspend fun getBoardById(boardId: Int): BoardEntity?

    /**
     * Insert a board if it doesn't exist, using IGNORE strategy to prevent CASCADE deletes.
     * Returns -1 if the board already exists, otherwise returns the row ID.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBoardIfNotExists(board: BoardEntity): Long

    @Update
    suspend fun updateBoard(board: BoardEntity)

    @Query("DELETE FROM boards WHERE id = :boardId")
    suspend fun deleteBoardById(boardId: Int)
    
    @Query("DELETE FROM boards")
    suspend fun deleteAllBoards()
    
    @Query("SELECT * FROM boards WHERE syncStatus = :status")
    suspend fun getBoardsBySyncStatus(status: SyncStatus): List<BoardEntity>
    
    @Query("SELECT * FROM boards WHERE syncStatus = :status")
    fun observeBoardsBySyncStatus(status: SyncStatus): Flow<List<BoardEntity>>
    
    @Query("UPDATE boards SET syncStatus = :status WHERE id = :boardId")
    suspend fun updateSyncStatus(boardId: Int, status: SyncStatus)

    /**
     * Undoes a local delete: clears the delete mark and leaves the row synced.
     *
     * Clearing only `syncStatus` is not enough. All queries on this table filter `deletedAt = 0`, so the
     * board would stay hidden, and the next sync would take it for a pending delete again.
     */
    @Query("UPDATE boards SET syncStatus = 'SYNCED', deletedAt = 0 WHERE id = :boardId")
    suspend fun undoLocalDelete(boardId: Int)

    /**
     * Discards a local edit: out of the queue and `lastModified` = 0, so the server version wins on the next
     * merge (with the edit time, the local copy would look newer).
     */
    @Query("UPDATE boards SET syncStatus = 'SYNCED', lastModified = 0 WHERE id = :boardId")
    suspend fun discardLocalUpdate(boardId: Int)
    
    @Query("SELECT * FROM boards ORDER BY lastModified DESC")
    suspend fun getAllBoardsSync(): List<BoardEntity>

    @Query("UPDATE boards SET etag = NULL WHERE id = :boardId")
    suspend fun clearBoardEtag(boardId: Int)
}

package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.desarrollodroide.nextcloudapps.data.database.entities.BoardEntity
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.data.database.entities.relations.BoardWithAcl
import com.desarrollodroide.nextcloudapps.data.database.entities.relations.BoardWithStacks
import kotlinx.coroutines.flow.Flow

@Dao
interface BoardDao {
    @Query("SELECT * FROM boards WHERE syncStatus != 'PENDING_DELETE' AND deletedAt = 0 ORDER BY lastModified DESC")
    fun observeBoards(): Flow<List<BoardEntity>>
    
    @Transaction
    @Query("SELECT * FROM boards WHERE syncStatus != 'PENDING_DELETE' AND deletedAt = 0 ORDER BY lastModified DESC")
    fun observeBoardsWithAcl(): Flow<List<BoardWithAcl>>
    
    @Query("SELECT * FROM boards WHERE id = :boardId AND deletedAt = 0")
    suspend fun getBoardById(boardId: Int): BoardEntity?
    
    @Transaction
    @Query("SELECT * FROM boards WHERE id = :boardId AND deletedAt = 0")
    fun observeBoardWithAcl(boardId: Int): Flow<BoardWithAcl?>
    
    @Transaction
    @Query("SELECT * FROM boards WHERE id = :boardId AND deletedAt = 0")
    fun observeBoardWithStacks(boardId: Int): Flow<BoardWithStacks?>
    
    /**
     * Insert a board if it doesn't exist, using IGNORE strategy to prevent CASCADE deletes.
     * Returns -1 if the board already exists, otherwise returns the row ID.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBoardIfNotExists(board: BoardEntity): Long

    /**
     * @deprecated Use upsertBoard() in BoardRepositoryImpl instead to prevent CASCADE deletes.
     * This method uses REPLACE which triggers DELETE+INSERT, causing CASCADE deletes on child tables.
     */
    @Deprecated("Use BoardRepositoryImpl.upsertBoard() instead to preserve foreign key relations")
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
    
    @Query("SELECT * FROM boards WHERE syncStatus = :status")
    fun observeBoardsBySyncStatus(status: SyncStatus): Flow<List<BoardEntity>>
    
    @Query("UPDATE boards SET syncStatus = :status WHERE id = :boardId")
    suspend fun updateSyncStatus(boardId: Int, status: SyncStatus)

    /**
     * Deshace un borrado local: quita la marca de borrado y lo deja sincronizado.
     *
     * QA-A5-01: descartar un «Delete board» pendiente sólo cambiaba `syncStatus`, y `deletedAt`
     * se quedaba puesto. Como TODAS las consultas de esta tabla filtran `deletedAt = 0`, el tablero
     * seguía escondido; y en el siguiente sync `handleLocalDeletedRemoteActive` lo volvía a marcar
     * `PENDING_DELETE` (`deletedAt > remote.lastModified`) y acababa borrado en el servidor. O sea:
     * el usuario descartaba el borrado y perdía el tablero igual.
     */
    @Query("UPDATE boards SET syncStatus = 'SYNCED', deletedAt = 0 WHERE id = :boardId")
    suspend fun undoLocalDelete(boardId: Int)

    /**
     * Descarta una edición local: fuera de la cola y `lastModified` = 0, para que en la siguiente
     * mezcla gane la versión del servidor (con la hora de la edición, la local parecía más nueva).
     */
    @Query("UPDATE boards SET syncStatus = 'SYNCED', lastModified = 0 WHERE id = :boardId")
    suspend fun discardLocalUpdate(boardId: Int)
    
    @Query("SELECT * FROM boards ORDER BY lastModified DESC")
    suspend fun getAllBoardsSync(): List<BoardEntity>

    @Query("SELECT COUNT(*) FROM boards WHERE syncStatus = 'PENDING_CREATE'")
    suspend fun getPendingCreateBoardsCount(): Int

    @Query("SELECT COUNT(*) FROM boards WHERE syncStatus = 'PENDING_UPDATE'")
    suspend fun getPendingUpdateBoardsCount(): Int

    @Query("SELECT COUNT(*) FROM boards WHERE syncStatus = 'PENDING_DELETE'")
    suspend fun getPendingDeleteBoardsCount(): Int

    @Query("UPDATE boards SET etag = NULL WHERE id = :boardId")
    suspend fun clearBoardEtag(boardId: Int)
}

package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.desarrollodroide.nextcloudapps.data.database.entities.CommentEntity
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface CommentDao {
    @Query("SELECT * FROM comments WHERE cardId = :cardId AND syncStatus != 'PENDING_DELETE' ORDER BY creationDateTime DESC")
    fun observeCommentsByCardId(cardId: Int): Flow<List<CommentEntity>>

    @Query("SELECT * FROM comments WHERE cardId = :cardId ORDER BY creationDateTime DESC")
    suspend fun getCommentsByCardId(cardId: Int): List<CommentEntity>

    @Query("SELECT * FROM comments WHERE cardId = :cardId AND syncStatus != 'PENDING_DELETE' ORDER BY creationDateTime DESC")
    suspend fun getVisibleCommentsByCardId(cardId: Int): List<CommentEntity>

    @Query("SELECT * FROM comments WHERE id = :commentId")
    suspend fun getCommentById(commentId: Int): CommentEntity?

    @Query("SELECT * FROM comments WHERE syncStatus IN ('PENDING_CREATE', 'PENDING_UPDATE', 'PENDING_DELETE')")
    suspend fun getPendingComments(): List<CommentEntity>

    @Query("SELECT * FROM comments WHERE syncStatus = :syncStatus")
    fun observeCommentsBySyncStatus(syncStatus: SyncStatus): Flow<List<CommentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertComment(comment: CommentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertComments(comments: List<CommentEntity>)

    @Query("UPDATE comments SET syncStatus = :syncStatus WHERE id = :commentId")
    suspend fun updateSyncStatus(commentId: Int, syncStatus: SyncStatus)

    @Query("UPDATE comments SET message = :message, syncStatus = :syncStatus WHERE id = :commentId")
    suspend fun updateCommentMessage(commentId: Int, message: String, syncStatus: SyncStatus)

    /**
     * DATA-19: re-apunta los comentarios de una card temporal a su id real.
     *
     * `replacePendingCard` borraba la card vieja antes de insertar la nueva, y como los comentarios
     * tienen `onDelete = CASCADE`, el borrado **se los llevaba por delante**: un comentario escrito
     * sin conexión sobre una card creada sin conexión desaparecía justo al sincronizar, que es el
     * momento en que el usuario da por hecho que ya está a salvo.
     */
    @Query("UPDATE comments SET cardId = :newId WHERE cardId = :oldId")
    suspend fun reassignCardId(oldId: Int, newId: Int)

    @Query("DELETE FROM comments WHERE cardId = :cardId")
    suspend fun deleteCommentsByCardId(cardId: Int)

    @Query("DELETE FROM comments WHERE cardId = :cardId AND syncStatus = 'SYNCED'")
    suspend fun deleteSyncedCommentsByCardId(cardId: Int)

    @Query("DELETE FROM comments WHERE id = :commentId")
    suspend fun deleteCommentById(commentId: Int)

    @Query("DELETE FROM comments")
    suspend fun deleteAllComments()
}

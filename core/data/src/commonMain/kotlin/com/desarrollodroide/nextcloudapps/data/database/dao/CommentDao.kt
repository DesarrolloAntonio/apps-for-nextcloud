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

    /** The text that was there is kept if it is the one of the server, see `CommentEntity.serverMessage`. */
    @Query("""
        UPDATE comments SET message = :message, syncStatus = :syncStatus,
            serverMessage = CASE WHEN syncStatus = 'SYNCED' THEN message ELSE serverMessage END
        WHERE id = :commentId
    """)
    suspend fun updateCommentMessage(commentId: Int, message: String, syncStatus: SyncStatus)

    /**
     * Re-points the comments of a temporary card to its real id.
     *
     * They hang from `cardId` with `onDelete = CASCADE`, so deleting the temporary card would take the
     * comments written offline with it.
     */
    @Query("UPDATE comments SET cardId = :newId WHERE cardId = :oldId")
    suspend fun reassignCardId(oldId: Int, newId: Int)

    /** Re-points the answers of a comment written offline to its real id, which is the one the server knows. */
    @Query("UPDATE comments SET replyTo = :newId WHERE replyTo = :oldId")
    suspend fun reassignReplyTo(oldId: Int, newId: Int)

    @Query("DELETE FROM comments WHERE cardId = :cardId AND syncStatus = 'SYNCED'")
    suspend fun deleteSyncedCommentsByCardId(cardId: Int)

    @Query("DELETE FROM comments WHERE id = :commentId")
    suspend fun deleteCommentById(commentId: Int)
}

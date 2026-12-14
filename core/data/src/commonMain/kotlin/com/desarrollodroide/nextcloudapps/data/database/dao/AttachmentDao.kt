package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.desarrollodroide.nextcloudapps.data.database.entities.AttachmentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AttachmentDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttachment(attachment: AttachmentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttachments(attachments: List<AttachmentEntity>)

    @Query("SELECT * FROM attachments WHERE cardId = :cardId")
    suspend fun getAttachmentsForCard(cardId: Int): List<AttachmentEntity>

    @Query("SELECT * FROM attachments WHERE cardId IN (SELECT id FROM cards WHERE stackId IN (SELECT id FROM stacks WHERE boardId = :boardId))")
    fun observeAttachmentsByBoardId(boardId: Int): Flow<List<AttachmentEntity>>

    @Query("DELETE FROM attachments WHERE cardId = :cardId")
    suspend fun deleteAttachmentsForCard(cardId: Int)

    /** Removes from the cache an attachment the server already considers deleted (`deletedAt != 0`). */
    @Query("DELETE FROM attachments WHERE id = :attachmentId")
    suspend fun deleteAttachmentById(attachmentId: Int)
}
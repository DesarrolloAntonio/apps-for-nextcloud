package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.desarrollodroide.nextcloudapps.data.database.entities.AttachmentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AttachmentDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttachments(attachments: List<AttachmentEntity>)

    @Query("SELECT * FROM attachments WHERE cardId = :cardId")
    suspend fun getAttachmentsForCard(cardId: Int): List<AttachmentEntity>

    @Query(
        "SELECT * FROM attachments WHERE cardId IN " +
            "(SELECT id FROM cards WHERE stackId IN (SELECT id FROM stacks WHERE boardId = :boardId))"
    )
    fun observeAttachmentsByBoardId(boardId: Int): Flow<List<AttachmentEntity>>

    @Query("DELETE FROM attachments WHERE cardId = :cardId")
    suspend fun deleteAttachmentsForCard(cardId: Int)

    @Transaction
    suspend fun replaceAttachmentsForCard(cardId: Int, attachments: List<AttachmentEntity>) {
        deleteAttachmentsForCard(cardId)
        insertAttachments(attachments)
    }
}

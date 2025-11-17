package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.desarrollodroide.nextcloudapps.data.database.entities.AttachmentEntity

@Dao
interface AttachmentDao {
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttachment(attachment: AttachmentEntity)
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttachments(attachments: List<AttachmentEntity>)
    
    @Query("SELECT * FROM attachments WHERE cardId = :cardId")
    suspend fun getAttachmentsForCard(cardId: Int): List<AttachmentEntity>
    
    @Query("DELETE FROM attachments WHERE cardId = :cardId")
    suspend fun deleteAttachmentsForCard(cardId: Int)
}
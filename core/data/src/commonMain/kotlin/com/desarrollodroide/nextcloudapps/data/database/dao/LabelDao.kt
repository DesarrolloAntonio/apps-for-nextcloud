package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.desarrollodroide.nextcloudapps.data.database.entities.CardLabelCrossRef
import com.desarrollodroide.nextcloudapps.data.database.entities.LabelEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LabelDao {
    @Query("SELECT * FROM labels WHERE boardId = :boardId")
    fun getLabelsByBoardId(boardId: Int): Flow<List<LabelEntity>>

    @Query("SELECT * FROM labels WHERE boardId = :boardId")
    suspend fun getLabelsByBoardIdSync(boardId: Int): List<LabelEntity>
    
    @Query("""
        SELECT labels.* FROM labels
        INNER JOIN card_label_cross_ref ON labels.id = card_label_cross_ref.labelId
        WHERE card_label_cross_ref.cardId = :cardId
    """)
    suspend fun getLabelsForCard(cardId: Int): List<LabelEntity>
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLabel(label: LabelEntity)
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLabels(labels: List<LabelEntity>)
    
    @Query("DELETE FROM labels WHERE boardId = :boardId")
    suspend fun deleteLabelsByBoardId(boardId: Int)
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCardLabelCrossRef(crossRef: CardLabelCrossRef)
    
    @Query("DELETE FROM card_label_cross_ref WHERE cardId = :cardId")
    suspend fun deleteCardLabelsByCardId(cardId: Int)
    
    @Query("DELETE FROM card_label_cross_ref WHERE cardId = :cardId AND labelId = :labelId")
    suspend fun deleteCardLabel(cardId: Int, labelId: Int)
    
    @Query("DELETE FROM labels")
    suspend fun deleteAllLabels()
}

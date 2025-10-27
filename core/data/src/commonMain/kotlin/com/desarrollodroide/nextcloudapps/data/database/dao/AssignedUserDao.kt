package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.desarrollodroide.nextcloudapps.data.database.entities.AssignedUserEntity

@Dao
interface AssignedUserDao {
    @Query("SELECT * FROM assigned_users WHERE cardId = :cardId")
    suspend fun getAssignedUsersForCard(cardId: Int): List<AssignedUserEntity>
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAssignedUser(assignedUser: AssignedUserEntity)
    
    @Query("DELETE FROM assigned_users WHERE cardId = :cardId AND participantUid = :participantUid")
    suspend fun deleteAssignedUser(cardId: Int, participantUid: String)
    
    @Query("DELETE FROM assigned_users WHERE cardId = :cardId")
    suspend fun deleteAssignedUsersForCard(cardId: Int)
}

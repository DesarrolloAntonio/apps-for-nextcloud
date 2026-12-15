package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.desarrollodroide.nextcloudapps.data.database.entities.AclRuleEntity

@Dao
interface AclRuleDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAclRules(aclRules: List<AclRuleEntity>)

    @Query("SELECT * FROM acl_rules WHERE boardId = :boardId")
    suspend fun getAclRulesByBoardId(boardId: Int): List<AclRuleEntity>

    @Query("DELETE FROM acl_rules WHERE boardId = :boardId")
    suspend fun deleteAclRulesByBoardId(boardId: Int)
}

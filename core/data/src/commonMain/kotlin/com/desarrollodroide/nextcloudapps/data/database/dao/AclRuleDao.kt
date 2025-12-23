package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.desarrollodroide.nextcloudapps.data.database.entities.AclRuleEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.relations.BoardWithAcl

@Dao
interface AclRuleDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAclRules(aclRules: List<AclRuleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAclRule(aclRule: AclRuleEntity)

    @Update
    suspend fun updateAclRule(aclRule: AclRuleEntity)

    @Query("SELECT * FROM acl_rules WHERE boardId = :boardId")
    suspend fun getAclRulesByBoardId(boardId: Int): List<AclRuleEntity>

    @Query("SELECT * FROM acl_rules WHERE id = :aclId")
    suspend fun getAclRuleById(aclId: Int): AclRuleEntity?

    @Query("DELETE FROM acl_rules WHERE boardId = :boardId")
    suspend fun deleteAclRulesByBoardId(boardId: Int)

    @Query("DELETE FROM acl_rules WHERE id = :aclId")
    suspend fun deleteAclRuleById(aclId: Int)

    @Transaction
    @Query("SELECT * FROM boards WHERE id = :boardId")
    suspend fun getBoardWithAcl(boardId: Int): BoardWithAcl?

    @Query("DELETE FROM acl_rules")
    suspend fun deleteAllAclRules()
}

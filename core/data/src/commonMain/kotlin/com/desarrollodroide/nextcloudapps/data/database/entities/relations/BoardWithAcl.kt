package com.desarrollodroide.nextcloudapps.data.database.entities.relations

import androidx.room.Embedded
import androidx.room.Relation
import com.desarrollodroide.nextcloudapps.data.database.entities.AclRuleEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BoardEntity

data class BoardWithAcl(
    @Embedded
    val board: BoardEntity,
    
    @Relation(
        parentColumn = "id",
        entityColumn = "boardId"
    )
    val acl: List<AclRuleEntity>
)

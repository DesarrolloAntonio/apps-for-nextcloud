package com.desarrollodroide.nextcloudapps.data.database.entities.relations

import androidx.room.Embedded
import androidx.room.Relation
import com.desarrollodroide.nextcloudapps.data.database.entities.BoardEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.LabelEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity

data class BoardWithStacks(
    @Embedded val board: BoardEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "boardId"
    )
    val stacks: List<StackEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "boardId"
    )
    val labels: List<LabelEntity>
)

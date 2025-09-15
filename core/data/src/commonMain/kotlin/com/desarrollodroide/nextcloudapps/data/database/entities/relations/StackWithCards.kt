package com.desarrollodroide.nextcloudapps.data.database.entities.relations

import androidx.room.Embedded
import androidx.room.Junction
import androidx.room.Relation
import com.desarrollodroide.nextcloudapps.data.database.entities.AssignedUserEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CardEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CardLabelCrossRef
import com.desarrollodroide.nextcloudapps.data.database.entities.LabelEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity

data class StackWithCards(
    @Embedded val stack: StackEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "stackId"
    )
    val cards: List<CardEntity>
)

data class CardWithDetails(
    @Embedded val card: CardEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "cardId"
    )
    val assignedUsers: List<AssignedUserEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = CardLabelCrossRef::class,
            parentColumn = "cardId",
            entityColumn = "labelId"
        )
    )
    val labels: List<LabelEntity>
)

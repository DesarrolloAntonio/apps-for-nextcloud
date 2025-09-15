package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "assigned_users",
    primaryKeys = ["id", "cardId"],
    foreignKeys = [
        ForeignKey(
            entity = CardEntity::class,
            parentColumns = ["id"],
            childColumns = ["cardId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("cardId")]
)
data class AssignedUserEntity(
    val id: Int,
    val cardId: Int,
    val participantUid: String,
    val participantDisplayName: String?,
    val participantPrimaryKey: String
)

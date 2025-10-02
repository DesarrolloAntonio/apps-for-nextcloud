package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "acl_rules",
    foreignKeys = [
        ForeignKey(
            entity = BoardEntity::class,
            parentColumns = ["id"],
            childColumns = ["boardId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["boardId"])]
)
data class AclRuleEntity(
    @PrimaryKey
    val id: Int,
    val boardId: Int,
    val participantPrimaryKey: String,
    val participantUid: String,
    val participantDisplayname: String?,
    val participantType: Int?,
    val type: Int,
    val permissionEdit: Boolean,
    val permissionShare: Boolean,
    val permissionManage: Boolean,
    val owner: Boolean
)

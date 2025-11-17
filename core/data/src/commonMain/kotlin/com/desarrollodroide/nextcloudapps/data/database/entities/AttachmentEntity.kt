package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "attachments",
    foreignKeys = [
        ForeignKey(
            entity = CardEntity::class,
            parentColumns = ["id"],
            childColumns = ["cardId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["cardId"])]
)
data class AttachmentEntity(
    @PrimaryKey
    val id: Int,
    val cardId: Int,
    val type: String,
    val data: String,
    val lastModified: Int,
    val createdAt: Int,
    val createdBy: String,
    val deletedAt: Int = 0,
    val extendedDataPath: String? = null,
    val extendedDataFileid: Int? = null,
    val extendedDataData: String? = null,
    val extendedDataFilesize: Long? = null,
    val extendedDataMimetype: String? = null,
    val extendedDataHasPreview: Boolean? = null,
    val extendedDataPermissions: Int? = null
)
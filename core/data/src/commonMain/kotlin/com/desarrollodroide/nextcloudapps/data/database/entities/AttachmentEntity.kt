package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/** The files of Deck and the ones of Files are numbered apart: two of them can have the same [id]. */
@Entity(
    tableName = "attachments",
    primaryKeys = ["id", "type"],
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
    val id: Int,
    val cardId: Int,
    /** `deck_file` or `file`. */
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
package com.desarrollodroide.nextcloudapps.model.deck

import kotlinx.serialization.Serializable

@Serializable
data class Attachment(
    val id: Long,
    val cardId: Long,
    val type: String,
    val data: String,
    val lastModified: Long,
    val createdAt: Long,
    val createdBy: String,
    val deletedAt: Long = 0,
    val extendedData: ExtendedData? = null
)

@Serializable
data class ExtendedData(
    val path: String? = null,
    val fileid: Long? = null,
    val data: String? = null,
    val filesize: Long,
    val mimetype: String,
    val info: FileInfo? = null,
    val hasPreview: Boolean? = null,
    val permissions: Int? = null,
    val attachmentCreator: AttachmentCreator? = null
)

@Serializable
data class AttachmentCreator(
    val displayName: String,
    val id: String,
    val email: String? = null
)

@Serializable
data class FileInfo(
    val dirname: String,
    val basename: String,
    val extension: String,
    val filename: String
)

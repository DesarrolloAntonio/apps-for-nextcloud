package com.desarrollodroide.nextcloudapps.network.model.response.deck

import kotlinx.serialization.Serializable

@Serializable
data class AttachmentDTO(
    val id: Int,
    val cardId: Int,
    val type: String, // "deck_file" or "file" (API v1.1+)
    val data: String,
    val lastModified: Int,
    val createdAt: Int,
    val createdBy: String,
    val deletedAt: Int = 0,
    val extendedData: ExtendedDataDTO? = null
)

@Serializable
data class ExtendedDataDTO(
    val path: String? = null,
    val fileid: Int? = null,
    val data: String? = null,
    val filesize: Long, // Keep as Long for file sizes
    val mimetype: String,
    val info: FileInfoDTO? = null,
    val hasPreview: Boolean? = null,
    val permissions: Int? = null,
    val attachmentCreator: AttachmentCreatorDTO? = null
)

@Serializable
data class AttachmentCreatorDTO(
    val displayName: String,
    val id: String,
    val email: String? = null
)

@Serializable
data class FileInfoDTO(
    val dirname: String,
    val basename: String,
    val extension: String,
    val filename: String
)

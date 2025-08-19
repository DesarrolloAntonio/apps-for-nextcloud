package com.desarrollodroide.nextcloudapps.network.model.response

import kotlinx.serialization.Serializable

@Serializable
data class AttachmentDTO(
    val id: Long,
    val cardId: Long,
    val type: String,
    val data: String,
    val lastModified: Long,
    val createdAt: Long,
    val createdBy: String,
    val deletedAt: Long = 0,
    val extendedData: ExtendedDataDTO? = null
)

@Serializable
data class ExtendedDataDTO(
    val filesize: Long,
    val mimetype: String,
    val info: FileInfoDTO? = null
)

@Serializable
data class FileInfoDTO(
    val dirname: String,
    val basename: String,
    val extension: String,
    val filename: String
)

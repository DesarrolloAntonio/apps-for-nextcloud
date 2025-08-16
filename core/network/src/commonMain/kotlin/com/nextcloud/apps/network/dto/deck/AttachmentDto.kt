package com.nextcloud.apps.network.dto.deck

import kotlinx.serialization.Serializable

@Serializable
data class AttachmentDto(
    val id: Long,
    val cardId: Long,
    val type: String,
    val data: String,
    val lastModified: Long,
    val createdAt: Long,
    val createdBy: String,
    val deletedAt: Long = 0,
    val extendedData: ExtendedDataDto? = null
)

@Serializable
data class ExtendedDataDto(
    val filesize: Long,
    val mimetype: String,
    val info: FileInfoDto? = null
)

@Serializable
data class FileInfoDto(
    val dirname: String,
    val basename: String,
    val extension: String,
    val filename: String
)

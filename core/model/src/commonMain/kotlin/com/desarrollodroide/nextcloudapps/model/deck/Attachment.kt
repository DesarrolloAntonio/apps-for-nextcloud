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
    val filesize: Long,
    val mimetype: String,
    val info: FileInfo? = null
)

@Serializable
data class FileInfo(
    val dirname: String,
    val basename: String,
    val extension: String,
    val filename: String
)

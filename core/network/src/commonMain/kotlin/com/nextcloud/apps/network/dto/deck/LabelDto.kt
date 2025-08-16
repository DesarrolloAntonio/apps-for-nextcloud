package com.nextcloud.apps.network.dto.deck

import kotlinx.serialization.Serializable

@Serializable
data class LabelDto(
    val id: Long,
    val title: String,
    val color: String,
    val boardId: Long,
    val cardId: Long? = null
)

@Serializable
data class CreateLabelRequestDto(
    val title: String,
    val color: String
)

@Serializable
data class UpdateLabelRequestDto(
    val title: String? = null,
    val color: String? = null
)

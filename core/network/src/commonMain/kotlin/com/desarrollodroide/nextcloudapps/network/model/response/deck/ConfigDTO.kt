package com.desarrollodroide.nextcloudapps.network.model.response.deck

import kotlinx.serialization.Serializable

@Serializable
data class ConfigDTO(
    val calendar: Boolean = false,
    val cardDetailsInModal: Boolean = false,
    val cardIdBadge: Boolean = false,
    val groupLimit: List<GroupLimitDTO>? = null
)

@Serializable
data class GroupLimitDTO(
    val id: String,
    val displayname: String
)

@Serializable
data class SetConfigRequestDTO(
    val value: String
)

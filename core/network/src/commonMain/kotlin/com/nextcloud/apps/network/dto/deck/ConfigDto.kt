package com.nextcloud.apps.network.dto.deck

import kotlinx.serialization.Serializable

@Serializable
data class ConfigResponseDto(
    val calendar: Boolean = false,
    val cardDetailsInModal: Boolean = false,
    val cardIdBadge: Boolean = false,
    val groupLimit: List<GroupLimitDto> = emptyList()
)

@Serializable
data class GroupLimitDto(
    val id: String,
    val displayname: String
)

@Serializable
data class SetConfigRequestDto(
    val value: String
)

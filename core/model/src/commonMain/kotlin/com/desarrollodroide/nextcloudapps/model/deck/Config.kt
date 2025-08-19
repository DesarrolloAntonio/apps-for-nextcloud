package com.desarrollodroide.nextcloudapps.model.deck

import kotlinx.serialization.Serializable

@Serializable
data class ConfigResponse(
    val calendar: Boolean = false,
    val cardDetailsInModal: Boolean = false,
    val cardIdBadge: Boolean = false,
    val groupLimit: List<GroupLimit> = emptyList()
)

@Serializable
data class GroupLimit(
    val id: String,
    val displayname: String
)

@Serializable
data class SetConfigRequest(
    val value: String
)

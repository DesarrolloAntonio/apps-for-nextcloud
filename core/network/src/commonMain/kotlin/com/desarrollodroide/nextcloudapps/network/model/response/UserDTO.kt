package com.desarrollodroide.nextcloudapps.network.model.response

import kotlinx.serialization.Serializable

@Serializable
data class OcsUserSearchResponse(
    val ocs: OcsData
)

@Serializable
data class OcsData(
    val meta: OcsMeta,
    val data: List<SearchResultDTO>
)

@Serializable
data class OcsMeta(
    val status: String,
    val statuscode: Int,
    val message: String? = null
)

@Serializable
data class SearchResultDTO(
    val id: String,
    val label: String,
    val icon: String? = null,
    val source: String? = null,
    val subline: String? = null,
    val shareWithDisplayNameUnique: String? = null
)

package com.desarrollodroide.nextcloudapps.network.model.response.maps

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FavoriteDTO(
    val id: Int,
    val lat: Double,
    val lng: Double,
    val name: String,
    val category: String = "",
    val comment: String = "",
    @SerialName("date_created")
    val dateCreated: Long = 0,
    @SerialName("date_modified")
    val dateModified: Long = 0,
    val extensions: String = ""
)

@Serializable
data class CreateFavoriteRequestDTO(
    val lat: Double,
    val lng: Double,
    val name: String,
    val category: String = "",
    val comment: String = ""
)

@Serializable
data class UpdateFavoriteRequestDTO(
    val lat: Double? = null,
    val lng: Double? = null,
    val name: String? = null,
    val category: String? = null,
    val comment: String? = null
)

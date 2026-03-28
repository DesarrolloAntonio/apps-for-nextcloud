package com.desarrollodroide.nextcloudapps.model.maps

import kotlinx.serialization.Serializable

@Serializable
data class MapFavorite(
    val id: Int,
    val lat: Double,
    val lng: Double,
    val name: String,
    val category: String = "",
    val comment: String = "",
    val dateCreated: Long = 0,
    val dateModified: Long = 0,
    val extensions: String = ""
)

@Serializable
data class CreateFavoriteRequest(
    val lat: Double,
    val lng: Double,
    val name: String,
    val category: String = "",
    val comment: String = ""
)

@Serializable
data class UpdateFavoriteRequest(
    val lat: Double? = null,
    val lng: Double? = null,
    val name: String? = null,
    val category: String? = null,
    val comment: String? = null
)

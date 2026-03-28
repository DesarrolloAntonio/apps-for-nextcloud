package com.desarrollodroide.nextcloudapps.network.mapper

import com.desarrollodroide.nextcloudapps.model.maps.CreateFavoriteRequest
import com.desarrollodroide.nextcloudapps.model.maps.MapFavorite
import com.desarrollodroide.nextcloudapps.model.maps.UpdateFavoriteRequest
import com.desarrollodroide.nextcloudapps.network.model.response.maps.CreateFavoriteRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.maps.FavoriteDTO
import com.desarrollodroide.nextcloudapps.network.model.response.maps.UpdateFavoriteRequestDTO

fun FavoriteDTO.toDomain(): MapFavorite = MapFavorite(
    id = id,
    lat = lat,
    lng = lng,
    name = name,
    category = category,
    comment = comment,
    dateCreated = dateCreated,
    dateModified = dateModified,
    extensions = extensions
)

fun CreateFavoriteRequest.toDTO(): CreateFavoriteRequestDTO = CreateFavoriteRequestDTO(
    lat = lat,
    lng = lng,
    name = name,
    category = category,
    comment = comment
)

fun UpdateFavoriteRequest.toDTO(): UpdateFavoriteRequestDTO = UpdateFavoriteRequestDTO(
    lat = lat,
    lng = lng,
    name = name,
    category = category,
    comment = comment
)

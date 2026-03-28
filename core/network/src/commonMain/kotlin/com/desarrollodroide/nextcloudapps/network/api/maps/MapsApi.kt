package com.desarrollodroide.nextcloudapps.network.api.maps

import com.desarrollodroide.nextcloudapps.network.model.response.maps.CreateFavoriteRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.maps.FavoriteDTO
import com.desarrollodroide.nextcloudapps.network.model.response.maps.UpdateFavoriteRequestDTO

interface MapsApi {

    // Favorites
    suspend fun getFavorites(): List<FavoriteDTO>

    suspend fun addFavorite(request: CreateFavoriteRequestDTO): FavoriteDTO

    suspend fun editFavorite(id: Int, request: UpdateFavoriteRequestDTO): FavoriteDTO

    suspend fun deleteFavorite(id: Int)
}

package com.desarrollodroide.nextcloudapps.data.repository.maps

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.maps.CreateFavoriteRequest
import com.desarrollodroide.nextcloudapps.model.maps.MapFavorite
import com.desarrollodroide.nextcloudapps.model.maps.UpdateFavoriteRequest

interface MapsRepository {

    suspend fun getFavorites(account: NextcloudAccount): Result<List<MapFavorite>>

    suspend fun addFavorite(
        account: NextcloudAccount,
        request: CreateFavoriteRequest
    ): Result<MapFavorite>

    suspend fun editFavorite(
        account: NextcloudAccount,
        id: Int,
        request: UpdateFavoriteRequest
    ): Result<MapFavorite>

    suspend fun deleteFavorite(account: NextcloudAccount, id: Int): Result<Unit>
}

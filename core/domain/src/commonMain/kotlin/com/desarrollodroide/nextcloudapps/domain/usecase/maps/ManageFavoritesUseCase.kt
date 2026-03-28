package com.desarrollodroide.nextcloudapps.domain.usecase.maps

import com.desarrollodroide.nextcloudapps.data.repository.maps.MapsRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.maps.CreateFavoriteRequest
import com.desarrollodroide.nextcloudapps.model.maps.MapFavorite
import com.desarrollodroide.nextcloudapps.model.maps.UpdateFavoriteRequest

class ManageFavoritesUseCase(
    private val mapsRepository: MapsRepository
) {
    suspend fun addFavorite(
        account: NextcloudAccount,
        lat: Double,
        lng: Double,
        name: String,
        category: String = "",
        comment: String = ""
    ): Result<MapFavorite> {
        val request = CreateFavoriteRequest(
            lat = lat,
            lng = lng,
            name = name,
            category = category,
            comment = comment
        )
        return mapsRepository.addFavorite(account, request)
    }

    suspend fun editFavorite(
        account: NextcloudAccount,
        id: Int,
        lat: Double? = null,
        lng: Double? = null,
        name: String? = null,
        category: String? = null,
        comment: String? = null
    ): Result<MapFavorite> {
        val request = UpdateFavoriteRequest(
            lat = lat,
            lng = lng,
            name = name,
            category = category,
            comment = comment
        )
        return mapsRepository.editFavorite(account, id, request)
    }

    suspend fun deleteFavorite(account: NextcloudAccount, id: Int): Result<Unit> {
        return mapsRepository.deleteFavorite(account, id)
    }
}

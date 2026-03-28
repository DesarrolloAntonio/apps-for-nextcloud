package com.desarrollodroide.nextcloudapps.domain.usecase.maps

import com.desarrollodroide.nextcloudapps.data.repository.maps.MapsRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.maps.MapFavorite

class GetFavoritesUseCase(
    private val mapsRepository: MapsRepository
) {
    suspend operator fun invoke(account: NextcloudAccount): Result<List<MapFavorite>> {
        return mapsRepository.getFavorites(account)
    }
}

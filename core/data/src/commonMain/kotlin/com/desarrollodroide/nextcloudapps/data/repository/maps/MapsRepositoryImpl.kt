package com.desarrollodroide.nextcloudapps.data.repository.maps

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.maps.CreateFavoriteRequest
import com.desarrollodroide.nextcloudapps.model.maps.MapFavorite
import com.desarrollodroide.nextcloudapps.model.maps.UpdateFavoriteRequest
import com.desarrollodroide.nextcloudapps.network.api.maps.MapsApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import com.desarrollodroide.nextcloudapps.network.mapper.toDTO

class MapsRepositoryImpl(
    private val mapsApi: MapsApi
) : MapsRepository {

    private val logger = Logger.withTag("MapsRepository")

    override suspend fun getFavorites(account: NextcloudAccount): Result<List<MapFavorite>> {
        return try {
            val favorites = mapsApi.getFavorites().map { it.toDomain() }
            logger.d { "Fetched ${favorites.size} favorites" }
            Result.success(favorites)
        } catch (e: Exception) {
            logger.w(e) { "Failed to fetch favorites" }
            Result.failure(e)
        }
    }

    override suspend fun addFavorite(
        account: NextcloudAccount,
        request: CreateFavoriteRequest
    ): Result<MapFavorite> {
        return try {
            val favorite = mapsApi.addFavorite(request.toDTO()).toDomain()
            Result.success(favorite)
        } catch (e: Exception) {
            logger.w(e) { "Failed to add favorite" }
            Result.failure(e)
        }
    }

    override suspend fun editFavorite(
        account: NextcloudAccount,
        id: Int,
        request: UpdateFavoriteRequest
    ): Result<MapFavorite> {
        return try {
            val favorite = mapsApi.editFavorite(id, request.toDTO()).toDomain()
            Result.success(favorite)
        } catch (e: Exception) {
            logger.w(e) { "Failed to edit favorite $id" }
            Result.failure(e)
        }
    }

    override suspend fun deleteFavorite(account: NextcloudAccount, id: Int): Result<Unit> {
        return try {
            mapsApi.deleteFavorite(id)
            Result.success(Unit)
        } catch (e: Exception) {
            logger.w(e) { "Failed to delete favorite $id" }
            Result.failure(e)
        }
    }
}

package com.desarrollodroide.nextcloudapps.data.repository

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.UserRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.User
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.NextcloudUserApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain

class UserRepositoryImpl(
    private val userApi: NextcloudUserApi
) : UserRepository {
    
    private val logger = Logger.withTag("UserRepository")
    
    override suspend fun searchUsers(
        account: NextcloudAccount,
        query: String,
        limit: Int
    ): Result<List<User>> {
        return try {
            if (query.length < 2) {
                return Result.success(emptyList())
            }
            
            logger.d { "Searching users with query: '$query'" }
            
            val response = userApi.searchUsers(
                search = query,
                itemType = "deck-board",
                shareTypes = listOf(0, 1),
                limit = limit
            )
            
            val users = response.ocs.data.map { it.toDomain() }
            
            logger.d { "Found ${users.size} results" }
            
            Result.success(users.distinctBy { it.username to it.isGroup })
        } catch (e: Exception) {
            logger.e("Failed to search users", e)
            Result.failure(e)
        }
    }
}

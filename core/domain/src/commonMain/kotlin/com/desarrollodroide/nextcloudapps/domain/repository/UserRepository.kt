package com.desarrollodroide.nextcloudapps.domain.repository

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.User

interface UserRepository {
    suspend fun searchUsers(
        account: NextcloudAccount,
        query: String,
        limit: Int = 10
    ): Result<List<User>>
}

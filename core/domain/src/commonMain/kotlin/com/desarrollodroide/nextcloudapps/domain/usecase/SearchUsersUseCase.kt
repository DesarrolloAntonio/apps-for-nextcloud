package com.desarrollodroide.nextcloudapps.domain.usecase

import com.desarrollodroide.nextcloudapps.domain.repository.UserRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.User

class SearchUsersUseCase(
    private val userRepository: UserRepository
) {
    suspend operator fun invoke(
        account: NextcloudAccount,
        query: String,
        limit: Int = 10
    ): Result<List<User>> {
        if (query.isBlank() || query.length < 2) {
            return Result.success(emptyList())
        }
        
        return userRepository.searchUsers(
            account = account,
            query = query.trim(),
            limit = limit
        )
    }
}

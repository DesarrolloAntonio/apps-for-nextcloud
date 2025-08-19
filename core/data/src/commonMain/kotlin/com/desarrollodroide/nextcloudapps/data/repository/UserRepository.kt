package com.desarrollodroide.nextcloudapps.data.repository

import com.desarrollodroide.nextcloudapps.model.User
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface UserRepository {
    suspend fun getUser(id: String): User?
    fun observeCurrentUser(): Flow<User?>
}

class UserRepositoryImpl : UserRepository {
    override suspend fun getUser(id: String): User? {
        // Implementation here
        return null
    }
    
    override fun observeCurrentUser(): Flow<User?> {
        return flowOf(null)
    }
}

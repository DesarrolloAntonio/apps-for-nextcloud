package com.nextcloud.apps.data.repository

import com.nextcloud.apps.model.User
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

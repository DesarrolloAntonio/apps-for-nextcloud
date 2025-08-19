//package com.nextcloud.apps.domain.usecase
//
//import com.nextcloud.apps.data.repository.UserRepository
//import com.nextcloud.apps.model.User
//
//class GetUserUseCase(
//    private val userRepository: UserRepository
//) {
//    suspend operator fun invoke(userId: String): User? {
//        return userRepository.getUser(userId)
//    }
//}

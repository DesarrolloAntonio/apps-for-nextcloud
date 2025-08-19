//package com.nextcloud.apps.domain.usecase.deck
//
//import com.nextcloud.apps.data.repository.DeckRepository
//import com.nextcloud.apps.model.NextcloudAccount
//import com.nextcloud.apps.model.deck.*
//
//class ManageStacksUseCase(
//    private val deckRepository: DeckRepository
//) {
//    suspend fun getStacks(
//        account: NextcloudAccount,
//        boardId: Long
//    ): Result<List<Stack>> {
//        return deckRepository.getStacks(account, boardId)
//    }
//
//    suspend fun createStack(
//        account: NextcloudAccount,
//        boardId: Long,
//        title: String,
//        order: Int = 999
//    ): Result<Stack> {
//        if (title.isBlank()) {
//            return Result.failure(IllegalArgumentException("Stack title cannot be empty"))
//        }
//        if (title.length > 100) {
//            return Result.failure(IllegalArgumentException("Stack title cannot exceed 100 characters"))
//        }
//
//        return deckRepository.createStack(account, boardId, title, order)
//    }
//
//    suspend fun updateStack(
//        account: NextcloudAccount,
//        boardId: Long,
//        stackId: Long,
//        title: String? = null,
//        order: Int? = null
//    ): Result<Stack> {
//        title?.let {
//            if (it.isBlank()) {
//                return Result.failure(IllegalArgumentException("Stack title cannot be empty"))
//            }
//            if (it.length > 100) {
//                return Result.failure(IllegalArgumentException("Stack title cannot exceed 100 characters"))
//            }
//        }
//
//        val request = UpdateStackRequest(
//            title = title,
//            order = order
//        )
//
//        return deckRepository.updateStack(account, boardId, stackId, request)
//    }
//
//    suspend fun deleteStack(
//        account: NextcloudAccount,
//        boardId: Long,
//        stackId: Long
//    ): Result<Unit> {
//        return deckRepository.deleteStack(account, boardId, stackId)
//    }
//}

//package com.desarrollodroide.nextcloudapps.domain.usecase.deck
//
//import com.desarrollodroide.nextcloudapps.data.repository.DeckRepository
//import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
//import com.desarrollodroide.nextcloudapps.model.deck.*
//
//class ManageCardsUseCase(
//    private val deckRepository: DeckRepository
//) {
//    suspend fun createCard(
//        account: NextcloudAccount,
//        boardId: Long,
//        stackId: Long,
//        title: String,
//        description: String? = null,
//        dueDate: String? = null
//    ): Result<Card> {
//        if (title.isBlank()) {
//            return Result.failure(IllegalArgumentException("Card title cannot be empty"))
//        }
//        if (title.length > 255) {
//            return Result.failure(IllegalArgumentException("Card title cannot exceed 255 characters"))
//        }
//
//        val request = CreateCardRequest(
//            title = title,
//            description = description,
//            duedate = dueDate
//        )
//
//        return deckRepository.createCard(account, boardId, stackId, request)
//    }
//
//    suspend fun updateCard(
//        account: NextcloudAccount,
//        boardId: Long,
//        stackId: Long,
//        cardId: Long,
//        title: String? = null,
//        description: String? = null,
//        dueDate: String? = null,
//        archived: Boolean? = null,
//        done: String? = null
//    ): Result<Card> {
//        title?.let {
//            if (it.isBlank()) {
//                return Result.failure(IllegalArgumentException("Card title cannot be empty"))
//            }
//            if (it.length > 255) {
//                return Result.failure(IllegalArgumentException("Card title cannot exceed 255 characters"))
//            }
//        }
//
//        val request = UpdateCardRequest(
//            title = title,
//            description = description,
//            duedate = dueDate,
//            archived = archived,
//            done = done
//        )
//
//        return deckRepository.updateCard(account, boardId, stackId, cardId, request)
//    }
//
//    suspend fun deleteCard(
//        account: NextcloudAccount,
//        boardId: Long,
//        stackId: Long,
//        cardId: Long
//    ): Result<Unit> {
//        return deckRepository.deleteCard(account, boardId, stackId, cardId)
//    }
//
//    suspend fun moveCard(
//        account: NextcloudAccount,
//        boardId: Long,
//        stackId: Long,
//        cardId: Long,
//        newStackId: Long,
//        position: Int
//    ): Result<Card> {
//        return deckRepository.reorderCard(
//            account = account,
//            boardId = boardId,
//            stackId = stackId,
//            cardId = cardId,
//            order = position,
//            newStackId = newStackId
//        )
//    }
//
//    suspend fun assignUser(
//        account: NextcloudAccount,
//        boardId: Long,
//        stackId: Long,
//        cardId: Long,
//        userId: String
//    ): Result<AssignedUser> {
//        return deckRepository.assignUserToCard(account, boardId, stackId, cardId, userId)
//    }
//
//    suspend fun unassignUser(
//        account: NextcloudAccount,
//        boardId: Long,
//        stackId: Long,
//        cardId: Long,
//        userId: String
//    ): Result<Unit> {
//        return deckRepository.unassignUserFromCard(account, boardId, stackId, cardId, userId)
//    }
//
//    suspend fun assignLabel(
//        account: NextcloudAccount,
//        boardId: Long,
//        stackId: Long,
//        cardId: Long,
//        labelId: Long
//    ): Result<Unit> {
//        return deckRepository.assignLabelToCard(account, boardId, stackId, cardId, labelId)
//    }
//
//    suspend fun removeLabel(
//        account: NextcloudAccount,
//        boardId: Long,
//        stackId: Long,
//        cardId: Long,
//        labelId: Long
//    ): Result<Unit> {
//        return deckRepository.removeLabelFromCard(account, boardId, stackId, cardId, labelId)
//    }
//}

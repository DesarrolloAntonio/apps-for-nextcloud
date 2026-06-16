package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.data.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.*
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

class ManageCardsUseCase(
    private val cardRepository: CardRepository
) {
    suspend fun createCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        title: String,
        description: String? = null,
        dueDate: String? = null
    ): Result<Card> {
        if (title.isBlank()) {
            return Result.failure(IllegalArgumentException("Card title cannot be empty"))
        }
        if (title.length > 255) {
            return Result.failure(IllegalArgumentException("Card title cannot exceed 255 characters"))
        }

        val request = CreateCardRequest(
            title = title,
            description = description,
            order = 999,
            duedate = dueDate
        )

        return cardRepository.createCard(account, boardId, stackId, request)
    }

    suspend fun updateCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        title: String? = null,
        description: String? = null,
        dueDate: String? = null,
        archived: Boolean? = null,
        done: String? = null
    ): Result<Card> {
        title?.let {
            if (it.isBlank()) {
                return Result.failure(IllegalArgumentException("Card title cannot be empty"))
            }
            if (it.length > 255) {
                return Result.failure(IllegalArgumentException("Card title cannot exceed 255 characters"))
            }
        }

        
        val request = UpdateCardRequest(
            title = title,
            description = description,
            type = "plain",
            owner = account.username,
            archived = archived,
            done = done,
            duedate = dueDate
        )

        return cardRepository.updateCard(account, boardId, stackId, cardId, request)
    }

    suspend fun deleteCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int
    ): Result<Unit> {
        return cardRepository.deleteCard(account, boardId, stackId, cardId)
    }

    suspend fun moveCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        newStackId: Int,
        position: Int
    ): Result<Card> {
        return cardRepository.reorderCard(
            account = account,
            boardId = boardId,
            stackId = stackId,
            cardId = cardId,
            order = position,
            newStackId = newStackId
        ).map { cards ->
            cards.find { it.id == cardId } ?: cards.first()
        }
    }

    suspend fun assignUser(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        userId: String
    ): Result<AssignedUser> {
        return cardRepository.assignUserToCard(account, boardId, stackId, cardId, userId)
    }

    suspend fun unassignUser(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        userId: String
    ): Result<Unit> {
        return cardRepository.unassignUserFromCard(account, boardId, stackId, cardId, userId)
    }

    suspend fun assignLabel(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        labelId: Int
    ): Result<Unit> {
        return cardRepository.assignLabelToCard(account, boardId, stackId, cardId, labelId)
    }

    suspend fun removeLabel(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        labelId: Int
    ): Result<Unit> {
        return cardRepository.removeLabelFromCard(account, boardId, stackId, cardId, labelId)
    }

    suspend fun toggleCardDone(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        isDone: Boolean,
        currentTitle: String,
        currentDescription: String? = null
    ): Result<Card> {
        val doneValue = if (!isDone) getCurrentTimestamp() else null

        val request = UpdateCardRequest(
            title = currentTitle,
            description = currentDescription,
            type = "plain",
            owner = account.username,
            done = doneValue
        )
        return cardRepository.updateCard(account, boardId, stackId, cardId, request)
    }

    suspend fun archiveCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        currentTitle: String,
        currentDescription: String? = null
    ): Result<Card> {
        val request = UpdateCardRequest(
            title = currentTitle,
            description = currentDescription,
            type = "plain",
            owner = account.username,
            archived = true
        )
        return cardRepository.updateCard(account, boardId, stackId, cardId, request)
    }

    suspend fun unarchiveCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        currentTitle: String,
        currentDescription: String? = null
    ): Result<Card> {
        val request = UpdateCardRequest(
            title = currentTitle,
            description = currentDescription,
            type = "plain",
            owner = account.username,
            archived = false
        )
        return cardRepository.updateCard(account, boardId, stackId, cardId, request)
    }

    @OptIn(ExperimentalTime::class)
    private fun getCurrentTimestamp(): String {
        val instant = Clock.System.now()
        return instant.toString()
    }

    suspend fun copyCardToBoard(
        account: NextcloudAccount,
        card: Card,
        targetBoardId: Int,
        targetStackId: Int
    ): Result<Card> {
        val request = CreateCardRequest(
            title = card.title,
            type = card.type,
            description = card.description,
            // Append to the end of the target stack (same convention as createCard,
            // line 30 above). Putting `order = 0` made cross-board moved cards land
            // at the top, which is rarely what the user wants.
            order = 999,
            duedate = card.duedate
        )
        return cardRepository.createCard(account, targetBoardId, targetStackId, request)
    }

    suspend fun moveCardToBoard(
        account: NextcloudAccount,
        card: Card,
        sourceBoardId: Int,
        sourceStackId: Int,
        targetBoardId: Int,
        targetStackId: Int
    ): Result<Card> {
        // A4: chain the delete result. Previously the delete Result was ignored,
        // so a successful copy + failed delete left the card in BOTH boards yet
        // reported overall success. Now the failure surfaces (the copy already
        // landed, so the user is told the move didn't fully complete instead of
        // silently ending up with a duplicate).
        return copyCardToBoard(account, card, targetBoardId, targetStackId)
            .mapCatching { copiedCard ->
                cardRepository.deleteCard(account, sourceBoardId, sourceStackId, card.id).getOrThrow()
                copiedCard
            }
    }
}

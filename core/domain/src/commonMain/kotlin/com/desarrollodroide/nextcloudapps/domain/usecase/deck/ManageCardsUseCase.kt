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
        // Offline-first copy: the repository inserts an optimistic placeholder card immediately
        // (keeping the due date the server's native clone drops) and reconciles it with the real
        // server clone — inline when online, otherwise drained by DeckSyncManager on reconnect.
        // The clone itself copies the description, the labels (re-created on the target board if
        // needed) and the assignees that can access the target board; the repository restores the
        // due date afterwards.
        return cardRepository.cloneCard(
            account = account,
            targetBoardId = targetBoardId,
            targetStackId = targetStackId,
            cardId = card.id
        )
    }

    suspend fun moveCardToBoard(
        account: NextcloudAccount,
        card: Card,
        sourceBoardId: Int,
        sourceStackId: Int,
        targetBoardId: Int,
        targetStackId: Int
    ): Result<Card> {
        // A real MOVE: reorder the SAME card into the target stack. The Deck server lets you
        // reorder a card into any stack you can edit — including one on another board (the
        // reorder controller ignores the path boardId) — so the card keeps its id and ALL of
        // its data: labels, assigned users, comments, attachments and due date. This is exactly
        // what dragging a card does. The old clone+delete created a brand-new card that dropped
        // the due date and any assignee lacking access to the target board.
        return cardRepository.reorderCard(
            account = account,
            boardId = targetBoardId,
            stackId = sourceStackId,
            cardId = card.id,
            order = 0,
            newStackId = targetStackId
        ).map { cards -> cards.find { it.id == card.id } ?: card }
    }
}

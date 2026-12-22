package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.*
import com.desarrollodroide.nextcloudapps.model.text.InvalidInputException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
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
            return Result.failure(InvalidInputException(UiMessage.CARD_TITLE_EMPTY))
        }
        if (title.length > 255) {
            return Result.failure(InvalidInputException(UiMessage.CARD_TITLE_TOO_LONG.text(255)))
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
        title: Patch<String> = Patch.Unchanged,
        description: Patch<String?> = Patch.Unchanged,
        dueDate: Patch<String?> = Patch.Unchanged,
        startDate: Patch<String?> = Patch.Unchanged,
        archived: Patch<Boolean> = Patch.Unchanged,
        done: Patch<String?> = Patch.Unchanged,
        color: Patch<String?> = Patch.Unchanged
    ): Result<Card> {
        title.orNull()?.let {
            if (it.isBlank()) {
                return Result.failure(InvalidInputException(UiMessage.CARD_TITLE_EMPTY))
            }
            if (it.length > 255) {
                return Result.failure(InvalidInputException(UiMessage.CARD_TITLE_TOO_LONG.text(255)))
            }
        }

        
        // Only the patched fields travel. CardRepositoryImpl fills everything else from the cached
        // card, because Deck's card PUT is a full replace.
        val request = UpdateCardRequest(
            title = title,
            description = description,
            duedate = dueDate,
            startdate = startDate,
            archived = archived,
            done = done,
            color = color
        )

        return cardRepository.updateCard(account, boardId, stackId, cardId, request)
    }

    /** Adds [text] at the end of the description, after whatever has been written in it from anywhere. */
    suspend fun appendToDescription(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        text: String
    ): Result<Card> =
        cardRepository.updateCard(account, boardId, stackId, cardId, UpdateCardRequest(appendToDescription = text))

    /** See [CardRepository.uploadedCardId]. */
    fun uploadedCardId(tempId: Int): Int? = cardRepository.uploadedCardId(tempId)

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
        isDone: Boolean
    ): Result<Card> {
        val doneValue = if (!isDone) getCurrentTimestamp() else null
        val request = UpdateCardRequest(done = Patch.Set(doneValue))
        return cardRepository.updateCard(account, boardId, stackId, cardId, request)
    }

    suspend fun archiveCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int
    ): Result<Card> {
        val request = UpdateCardRequest(archived = Patch.Set(true))
        return cardRepository.updateCard(account, boardId, stackId, cardId, request)
    }

    suspend fun unarchiveCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int
    ): Result<Card> {
        val request = UpdateCardRequest(archived = Patch.Set(false))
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
        sourceStackId: Int,
        targetBoardId: Int,
        targetStackId: Int
    ): Result<Card> {
        // A real MOVE: reorder the SAME card into the target stack. The Deck server lets you reorder a card
        // into any stack you can edit — including one on another board (the reorder controller ignores the path
        // boardId) — so the card keeps its id and ALL of its data: labels, assigned users, comments,
        // attachments and due date. This is exactly what dragging a card does. Clone + delete would create a
        // new card without the due date and without any assignee lacking access to the target board.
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

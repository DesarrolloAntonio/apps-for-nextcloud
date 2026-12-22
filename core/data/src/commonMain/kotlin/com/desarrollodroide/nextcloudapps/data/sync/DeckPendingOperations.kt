package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.comment.CommentRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.PendingCardLabel
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperationType
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.cardLabelOperationId
import com.desarrollodroide.nextcloudapps.model.deck.userAssignmentOperationId
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.text
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** Everything Deck has waiting to be uploaded, in the form the "Pending Sync" sheet shows it. */
internal class DeckPendingOperations(
    private val boards: BoardRepository,
    private val stacks: StackRepository,
    private val cards: CardRepository,
    private val comments: CommentRepository
) {
    /** Newest first. */
    fun observe(): Flow<List<PendingSyncOperation>> =
        combine(queues()) { lists -> lists.flatMap { it }.sortedByDescending { it.timestamp } }

    private fun queues(): List<Flow<List<PendingSyncOperation>>> = listOf(
        boards.observePendingCreateBoards().toOperations {
            it.operation(
                PendingSyncOperationType.BOARD_CREATE,
                UiMessage.PENDING_BOARD_CREATE.text(it.title),
                UiMessage.PENDING_BOARD_CREATE_DETAIL.text()
            )
        },
        boards.observePendingUpdateBoards().toOperations {
            it.operation(
                PendingSyncOperationType.BOARD_UPDATE,
                UiMessage.PENDING_BOARD_UPDATE.text(it.title),
                UiMessage.PENDING_BOARD_UPDATE_DETAIL.text()
            )
        },
        boards.observePendingDeleteBoards().toOperations {
            it.operation(
                PendingSyncOperationType.BOARD_DELETE,
                UiMessage.PENDING_BOARD_DELETE.text(it.title),
                UiMessage.PENDING_BOARD_DELETE_DETAIL.text()
            )
        },
        stacks.observeAllPendingCreateStacks().toOperations {
            it.operation(PendingSyncOperationType.STACK_CREATE, UiMessage.PENDING_LIST_CREATE_DETAIL.text())
        },
        stacks.observeAllPendingUpdateStacks().toOperations {
            it.operation(PendingSyncOperationType.STACK_UPDATE, UiMessage.PENDING_LIST_UPDATE_DETAIL.text())
        },
        stacks.observeAllPendingDeleteStacks().toOperations {
            it.operation(PendingSyncOperationType.STACK_DELETE, UiMessage.PENDING_LIST_DELETE_DETAIL.text())
        },
        cards.observePendingCreateCards().toOperations {
            it.operation(
                PendingSyncOperationType.CARD_CREATE,
                UiMessage.PENDING_CARD_CREATE.text(it.title),
                UiMessage.PENDING_CARD_CREATE_DETAIL.text()
            )
        },
        cards.observePendingUpdateCards().toOperations {
            it.operation(
                PendingSyncOperationType.CARD_UPDATE,
                UiMessage.PENDING_CARD_UPDATE.text(it.title),
                UiMessage.PENDING_CARD_UPDATE_DETAIL.text()
            )
        },
        cards.observePendingDeleteCards().toOperations {
            it.operation(
                PendingSyncOperationType.CARD_DELETE,
                UiMessage.PENDING_CARD_DELETE.text(it.title),
                UiMessage.PENDING_CARD_DELETE_DETAIL.text()
            )
        },
        cards.observePendingCloneCards().toOperations {
            it.operation(
                PendingSyncOperationType.CARD_CLONE,
                UiMessage.PENDING_CARD_COPY.text(it.title),
                UiMessage.PENDING_CARD_COPY_DETAIL.text()
            )
        },
        boards.observePendingCreateLabels().toOperations {
            it.operation(
                PendingSyncOperationType.LABEL_CREATE,
                UiMessage.PENDING_LABEL_CREATE.text(it.title),
                UiMessage.PENDING_LABEL_CREATE_DETAIL.text()
            )
        },
        boards.observePendingUpdateLabels().toOperations {
            it.operation(
                PendingSyncOperationType.LABEL_UPDATE,
                UiMessage.PENDING_LABEL_UPDATE.text(it.title),
                UiMessage.PENDING_LABEL_UPDATE_DETAIL.text()
            )
        },
        boards.observePendingDeleteLabels().toOperations {
            it.operation(
                PendingSyncOperationType.LABEL_DELETE,
                UiMessage.PENDING_LABEL_DELETE.text(it.title),
                UiMessage.PENDING_LABEL_DELETE_DETAIL.text()
            )
        },
        comments.observePendingCreateComments().toOperations {
            it.operation(PendingSyncOperationType.COMMENT_CREATE, UiMessage.PENDING_COMMENT_CREATE.text())
        },
        comments.observePendingUpdateComments().toOperations {
            it.operation(PendingSyncOperationType.COMMENT_UPDATE, UiMessage.PENDING_COMMENT_UPDATE.text())
        },
        comments.observePendingDeleteComments().toOperations {
            it.operation(PendingSyncOperationType.COMMENT_DELETE, UiMessage.PENDING_COMMENT_DELETE.text())
        },
        cards.observePendingAssignUsers().toOperations {
            it.operation(PendingSyncOperationType.USER_ASSIGN, UiMessage.PENDING_USER_ASSIGN.text())
        },
        cards.observePendingUnassignUsers().toOperations {
            it.operation(PendingSyncOperationType.USER_UNASSIGN, UiMessage.PENDING_USER_UNASSIGN.text())
        },
        cards.observePendingLabelAssignments().toOperations {
            it.operation(PendingSyncOperationType.LABEL_ASSIGN, UiMessage.PENDING_LABEL_ASSIGN.text(it.labelTitle))
        },
        cards.observePendingLabelRemovals().toOperations {
            it.operation(PendingSyncOperationType.LABEL_UNASSIGN, UiMessage.PENDING_LABEL_UNASSIGN.text(it.labelTitle))
        }
    )

    private fun <T> Flow<List<T>>.toOperations(
        transform: (T) -> PendingSyncOperation
    ): Flow<List<PendingSyncOperation>> = map { pending -> pending.map(transform) }

    private fun Board.operation(type: PendingSyncOperationType, title: UiText, description: UiText) =
        operation(type, id, title, description, lastModified)

    private fun Stack.operation(type: PendingSyncOperationType, description: UiText) =
        operation(type, id, UiMessage.PENDING_LIST.text(title), description, lastModified)

    private fun Card.operation(type: PendingSyncOperationType, title: UiText, description: UiText) =
        operation(type, id, title, description, lastModified)

    private fun Label.operation(type: PendingSyncOperationType, title: UiText, description: UiText) =
        operation(type, id, title, description, lastModified)

    private fun Comment.operation(type: PendingSyncOperationType, title: UiText) =
        operation(type, id, title, description = UiText.Raw(message.take(50)), timestamp = 0)

    private fun operation(
        type: PendingSyncOperationType,
        entityId: Int,
        title: UiText,
        description: UiText,
        timestamp: Long
    ) = PendingSyncOperation(
        id = "${type.name.lowercase()}_$entityId",
        type = type,
        title = title,
        description = description,
        entityId = entityId,
        timestamp = timestamp
    )

    // These two carry in the id what they hang from the card: both are needed to discard them.

    private fun AssignedUser.operation(type: PendingSyncOperationType, title: UiText) = PendingSyncOperation(
        id = userAssignmentOperationId(type, cardId, participant.uid),
        type = type,
        title = title,
        description = UiText.Raw(participant.displayname ?: participant.uid),
        entityId = cardId,
        timestamp = 0
    )

    private fun PendingCardLabel.operation(type: PendingSyncOperationType, title: UiText) = PendingSyncOperation(
        id = cardLabelOperationId(type, cardId, labelId),
        type = type,
        title = title,
        description = UiText.Raw(cardTitle),
        entityId = cardId,
        timestamp = 0
    )
}

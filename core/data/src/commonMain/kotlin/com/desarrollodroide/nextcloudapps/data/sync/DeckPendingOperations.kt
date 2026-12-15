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
            it.operation(PendingSyncOperationType.BOARD_CREATE, "Create board: ${it.title}", "Creating new board")
        },
        boards.observePendingUpdateBoards().toOperations {
            it.operation(PendingSyncOperationType.BOARD_UPDATE, "Update board: ${it.title}", "Saving changes to board")
        },
        boards.observePendingDeleteBoards().toOperations {
            it.operation(PendingSyncOperationType.BOARD_DELETE, "Delete board: ${it.title}", "Removing board from server")
        },
        stacks.observeAllPendingCreateStacks().toOperations {
            it.operation(PendingSyncOperationType.STACK_CREATE, "Creating new stack")
        },
        stacks.observeAllPendingUpdateStacks().toOperations {
            it.operation(PendingSyncOperationType.STACK_UPDATE, "Updating stack")
        },
        stacks.observeAllPendingDeleteStacks().toOperations {
            it.operation(PendingSyncOperationType.STACK_DELETE, "Deleting stack")
        },
        cards.observePendingCreateCards().toOperations {
            it.operation(PendingSyncOperationType.CARD_CREATE, "Create card: ${it.title}", "Creating new card")
        },
        cards.observePendingUpdateCards().toOperations {
            it.operation(PendingSyncOperationType.CARD_UPDATE, "Update card: ${it.title}", "Saving changes to card")
        },
        cards.observePendingDeleteCards().toOperations {
            it.operation(PendingSyncOperationType.CARD_DELETE, "Delete card: ${it.title}", "Removing card from server")
        },
        cards.observePendingCloneCards().toOperations {
            it.operation(PendingSyncOperationType.CARD_CLONE, "Copy card: ${it.title}", "Copying card to another board")
        },
        boards.observePendingCreateLabels().toOperations {
            it.operation(PendingSyncOperationType.LABEL_CREATE, "Create label: ${it.title}", "Creating new label")
        },
        boards.observePendingUpdateLabels().toOperations {
            it.operation(PendingSyncOperationType.LABEL_UPDATE, "Update label: ${it.title}", "Saving changes to label")
        },
        boards.observePendingDeleteLabels().toOperations {
            it.operation(PendingSyncOperationType.LABEL_DELETE, "Delete label: ${it.title}", "Removing label from server")
        },
        comments.observePendingCreateComments().toOperations {
            it.operation(PendingSyncOperationType.COMMENT_CREATE, "Create comment")
        },
        comments.observePendingUpdateComments().toOperations {
            it.operation(PendingSyncOperationType.COMMENT_UPDATE, "Update comment")
        },
        comments.observePendingDeleteComments().toOperations {
            it.operation(PendingSyncOperationType.COMMENT_DELETE, "Delete comment")
        },
        cards.observePendingAssignUsers().toOperations {
            it.operation(PendingSyncOperationType.USER_ASSIGN, "Assign user")
        },
        cards.observePendingUnassignUsers().toOperations {
            it.operation(PendingSyncOperationType.USER_UNASSIGN, "Unassign user")
        },
        cards.observePendingLabelAssignments().toOperations {
            it.operation(PendingSyncOperationType.LABEL_ASSIGN, "Add label: ${it.labelTitle}")
        },
        cards.observePendingLabelRemovals().toOperations {
            it.operation(PendingSyncOperationType.LABEL_UNASSIGN, "Remove label: ${it.labelTitle}")
        }
    )

    private fun <T> Flow<List<T>>.toOperations(
        transform: (T) -> PendingSyncOperation
    ): Flow<List<PendingSyncOperation>> = map { pending -> pending.map(transform) }

    private fun Board.operation(type: PendingSyncOperationType, title: String, description: String) =
        operation(type, id, title, description, lastModified)

    private fun Stack.operation(type: PendingSyncOperationType, description: String) =
        operation(type, id, "Stack: $title", description, lastModified)

    private fun Card.operation(type: PendingSyncOperationType, title: String, description: String) =
        operation(type, id, title, description, lastModified)

    private fun Label.operation(type: PendingSyncOperationType, title: String, description: String) =
        operation(type, id, title, description, lastModified)

    private fun Comment.operation(type: PendingSyncOperationType, title: String) =
        operation(type, id, title, description = message.take(50), timestamp = 0)

    private fun operation(
        type: PendingSyncOperationType,
        entityId: Int,
        title: String,
        description: String,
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

    private fun AssignedUser.operation(type: PendingSyncOperationType, title: String) = PendingSyncOperation(
        id = userAssignmentOperationId(type, cardId, participant.uid),
        type = type,
        title = title,
        description = participant.displayname ?: participant.uid,
        entityId = cardId,
        timestamp = 0
    )

    private fun PendingCardLabel.operation(type: PendingSyncOperationType, title: String) = PendingSyncOperation(
        id = cardLabelOperationId(type, cardId, labelId),
        type = type,
        title = title,
        description = cardTitle,
        entityId = cardId,
        timestamp = 0
    )
}

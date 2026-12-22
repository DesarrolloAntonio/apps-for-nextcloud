package com.desarrollodroide.nextcloudapps.model.deck

import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText

data class PendingSyncOperation(
    val id: String,
    val type: PendingSyncOperationType,
    val title: UiText,
    val description: UiText,
    val entityId: Int,
    val timestamp: Long
)

enum class PendingSyncOperationType {
    BOARD_CREATE,
    BOARD_UPDATE,
    BOARD_DELETE,
    STACK_CREATE,
    STACK_UPDATE,
    STACK_DELETE,
    CARD_CREATE,
    CARD_UPDATE,
    CARD_DELETE,
    CARD_CLONE,
    LABEL_CREATE,
    LABEL_UPDATE,
    LABEL_DELETE,
    COMMENT_CREATE,
    COMMENT_UPDATE,
    COMMENT_DELETE,
    USER_ASSIGN,
    USER_UNASSIGN,
    LABEL_ASSIGN,
    LABEL_UNASSIGN;

    /**
     * What happens when this operation is **discarded**, so the user can be told. It depends on the type: only
     * what was created offline is lost for good.
     */
    val discardConsequence: UiMessage
        get() = when (this) {
            BOARD_CREATE, STACK_CREATE, CARD_CREATE, CARD_CLONE, LABEL_CREATE, COMMENT_CREATE ->
                UiMessage.DISCARD_LOSES_IT
            BOARD_DELETE, STACK_DELETE, CARD_DELETE, LABEL_DELETE, COMMENT_DELETE ->
                UiMessage.DISCARD_CANCELS_DELETION
            USER_ASSIGN, USER_UNASSIGN ->
                UiMessage.DISCARD_DROPS_ASSIGNMENT
            LABEL_ASSIGN, LABEL_UNASSIGN ->
                UiMessage.DISCARD_DROPS_LABEL
            BOARD_UPDATE, STACK_UPDATE, CARD_UPDATE, LABEL_UPDATE, COMMENT_UPDATE ->
                UiMessage.DISCARD_RESTORES_SERVER
        }
}

/**
 * Id of a USER_ASSIGN / USER_UNASSIGN operation. It carries the user inside because `entityId` is
 * the card, and both are needed to discard it. [assignedUserUid] reads it with this same format.
 */
fun userAssignmentOperationId(type: PendingSyncOperationType, cardId: Int, uid: String): String =
    "${type.name.lowercase()}_${cardId}_$uid"

/** The user of a USER_ASSIGN / USER_UNASSIGN operation; null for any other. */
val PendingSyncOperation.assignedUserUid: String?
    get() = when (type) {
        PendingSyncOperationType.USER_ASSIGN,
        PendingSyncOperationType.USER_UNASSIGN ->
            id.removePrefix(userAssignmentOperationId(type, entityId, uid = ""))
        else -> null
    }

/**
 * Id of a LABEL_ASSIGN / LABEL_UNASSIGN operation. Same as the user assignments: `entityId` is the
 * card and the label goes inside the id, because both are needed to discard it. [pendingLabelId]
 * reads it with this same format.
 */
fun cardLabelOperationId(type: PendingSyncOperationType, cardId: Int, labelId: Int): String =
    "${type.name.lowercase()}_${cardId}_$labelId"

/** The label of a LABEL_ASSIGN / LABEL_UNASSIGN operation; null for any other. */
val PendingSyncOperation.pendingLabelId: Int?
    get() = when (type) {
        PendingSyncOperationType.LABEL_ASSIGN,
        PendingSyncOperationType.LABEL_UNASSIGN ->
            id.removePrefix("${type.name.lowercase()}_${entityId}_").toIntOrNull()
        else -> null
    }

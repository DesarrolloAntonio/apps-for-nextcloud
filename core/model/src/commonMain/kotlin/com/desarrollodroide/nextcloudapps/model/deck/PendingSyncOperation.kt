package com.desarrollodroide.nextcloudapps.model.deck

import kotlinx.serialization.Serializable

@Serializable
data class PendingSyncOperation(
    val id: String,
    val type: PendingSyncOperationType,
    val title: String,
    val description: String,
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
     * What really happens when this operation is **discarded**, so the user can be told.
     *
     * The dialog always said "It only exists on this device, so it will be lost", and that is only
     * true for what was created offline. Discarding an **edit** keeps the local change (which stays
     * different from the server until the next sync) and discarding a **delete** brings back what was
     * deleted.
     */
    val discardConsequence: String
        get() = when (this) {
            BOARD_CREATE, STACK_CREATE, CARD_CREATE, CARD_CLONE, LABEL_CREATE, COMMENT_CREATE ->
                "It only exists on this device, so it will be lost."
            BOARD_DELETE, STACK_DELETE, CARD_DELETE, LABEL_DELETE, COMMENT_DELETE ->
                "The deletion is cancelled: it stays as it was."
            USER_ASSIGN, USER_UNASSIGN ->
                "The assignment change is dropped and never reaches the server."
            LABEL_ASSIGN, LABEL_UNASSIGN ->
                "The label change is dropped and never reaches the server."
            BOARD_UPDATE, STACK_UPDATE, CARD_UPDATE, LABEL_UPDATE, COMMENT_UPDATE ->
                "The change stays on this device but is no longer queued, so the server keeps its " +
                    "own version until something else updates it."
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

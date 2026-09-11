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
    USER_UNASSIGN
}

/**
 * Id de una operación USER_ASSIGN / USER_UNASSIGN. Lleva el usuario dentro porque `entityId` es la
 * card, y para descartarla hacen falta los dos. [assignedUserUid] lo lee con este mismo formato.
 */
fun userAssignmentOperationId(type: PendingSyncOperationType, cardId: Int, uid: String): String =
    "${type.name.lowercase()}_${cardId}_$uid"

/** El usuario de una operación USER_ASSIGN / USER_UNASSIGN; null para cualquier otra. */
val PendingSyncOperation.assignedUserUid: String?
    get() = when (type) {
        PendingSyncOperationType.USER_ASSIGN,
        PendingSyncOperationType.USER_UNASSIGN ->
            id.removePrefix(userAssignmentOperationId(type, entityId, uid = ""))
        else -> null
    }

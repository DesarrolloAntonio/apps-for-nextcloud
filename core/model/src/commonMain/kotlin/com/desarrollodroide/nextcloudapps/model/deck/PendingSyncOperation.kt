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
     * Qué pasa de verdad al **descartar** esta operación, para poder decírselo al usuario.
     *
     * QA-A5-03: el diálogo decía siempre «It only exists on this device, so it will be lost», y eso
     * sólo es cierto para lo que se creó sin red. Descartar una **edición** conserva el cambio
     * local (que se queda distinto del servidor hasta el siguiente sync) y descartar un **borrado**
     * devuelve lo borrado.
     */
    val consecuenciaAlDescartar: String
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

/**
 * Id de una operación LABEL_ASSIGN / LABEL_UNASSIGN. Igual que las asignaciones de usuario:
 * `entityId` es la tarjeta y la etiqueta va dentro del id, porque para descartarla hacen falta las
 * dos. [pendingLabelId] lo lee con este mismo formato.
 */
fun cardLabelOperationId(type: PendingSyncOperationType, cardId: Int, labelId: Int): String =
    "${type.name.lowercase()}_${cardId}_$labelId"

/** La etiqueta de una operación LABEL_ASSIGN / LABEL_UNASSIGN; null para cualquier otra. */
val PendingSyncOperation.pendingLabelId: Int?
    get() = when (type) {
        PendingSyncOperationType.LABEL_ASSIGN,
        PendingSyncOperationType.LABEL_UNASSIGN ->
            id.removePrefix("${type.name.lowercase()}_${entityId}_").toIntOrNull()
        else -> null
    }

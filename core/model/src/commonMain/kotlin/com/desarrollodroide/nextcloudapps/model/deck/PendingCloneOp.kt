package com.desarrollodroide.nextcloudapps.model.deck

/**
 * A queued offline copy-card-to-board operation.
 *
 * Bridges the optimistic placeholder card (negative [tempCardId], status PENDING_CLONE) to the
 * server clone that will replace it once connectivity returns. [restoreDuedate] carries the source
 * card's due date, which the server's native clone endpoint drops and we restore afterwards.
 */
data class PendingCloneOp(
    val tempCardId: Int,
    val sourceCardId: Int,
    val targetBoardId: Int,
    val targetStackId: Int,
    val restoreDuedate: String?
)

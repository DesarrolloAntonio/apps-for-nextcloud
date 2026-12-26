package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.database.dao.CardDao
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus

/*
 * The `pendingFields` column of cards, boards and lists: what the user has changed offline.
 *
 * The PUTs of Deck replace everything, so a change made offline goes up with the rest as the server has it by then.
 * Otherwise archiving a board would undo the new name it was given on the web.
 */

/** The names in the column. */
internal fun String?.pendingFieldSet(): Set<String> = this?.split(",")?.filter { it.isNotBlank() }?.toSet().orEmpty()

/**
 * The column of a row that was [status] and [current] after touching [fields] too.
 *
 * `null` = already queued without a record of what was edited: it has to keep uploading in full.
 */
internal fun pendingFieldsAfter(current: String?, status: SyncStatus, fields: Set<String>): String? = when {
    status == SyncStatus.PENDING_UPDATE && current == null -> null
    // Of a change that has already gone up.
    status == SyncStatus.SYNCED -> fields.joinToString(",")
    else -> (current.pendingFieldSet() + fields).joinToString(",")
}

/** A card of the list was created, changed or deleted here, and the server does not know yet. */
internal suspend fun CardDao.hasSomethingToUpload(stackId: Int): Boolean =
    getCardsByStackId(stackId).any { it.syncStatus != SyncStatus.SYNCED }

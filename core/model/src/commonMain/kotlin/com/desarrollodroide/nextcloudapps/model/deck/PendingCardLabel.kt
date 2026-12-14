package com.desarrollodroide.nextcloudapps.model.deck

/**
 * A label added or removed offline that has not reached the server yet.
 *
 * It carries the titles because the "Pending Sync" sheet draws them and the drain already has them
 * at hand: asking for them again from the UI would mean one query per row.
 */
data class PendingCardLabel(
    val cardId: Int,
    val labelId: Int,
    val cardTitle: String,
    val labelTitle: String
)

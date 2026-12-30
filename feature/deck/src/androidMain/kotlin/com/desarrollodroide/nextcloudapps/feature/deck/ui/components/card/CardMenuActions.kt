package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card

import com.desarrollodroide.nextcloudapps.model.deck.Card

/** What can be done from the menu of a card. The menu draws all of them, so none can be left out. */
data class CardMenuActions(
    val onDetails: (Card) -> Unit,
    val onEditTitle: (Card) -> Unit,
    val onAssignToMe: (Card) -> Unit,
    val onUnassignMyself: (Card) -> Unit,
    val onToggleDone: (Card) -> Unit,
    val onMoveOrCopy: (Card) -> Unit,
    val onArchive: (Card) -> Unit,
    val onUnarchive: (Card) -> Unit,
    val onDelete: (Card) -> Unit
)

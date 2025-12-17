package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card

import com.desarrollodroide.nextcloudapps.model.deck.Card

interface CardMenuActions {
    fun onCardDetails(card: Card) = Unit
    fun onEditTitle(card: Card) = Unit
    fun onAssignToMe(card: Card) = Unit
    fun onUnassignMyself(card: Card) = Unit
    fun onToggleMarkDone(card: Card) = Unit
    fun onMoveCopyCard(card: Card) = Unit
    fun onArchiveCard(card: Card) = Unit
    fun onUnarchiveCard(card: Card) = Unit
    fun onDeleteCard(card: Card) = Unit
}

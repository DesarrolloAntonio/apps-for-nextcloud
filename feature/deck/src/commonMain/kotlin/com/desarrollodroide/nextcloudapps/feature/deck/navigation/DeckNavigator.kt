package com.desarrollodroide.nextcloudapps.feature.deck.navigation

interface DeckNavigator {
    fun navigateToBoardDetail(boardId: Long)
    fun navigateToBoardDetails(boardId: Long)
    fun navigateToCardDetails(cardId: Long)
    fun navigateUp()
}
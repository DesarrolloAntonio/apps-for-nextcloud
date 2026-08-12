package com.desarrollodroide.nextcloudapps.feature.deck.navigation

interface DeckNavigator {
    fun navigateToBoardDetails(boardId: Int)
    fun navigateToCardDetails(boardId: Int, cardId: Int)
    fun navigateToUpcomingCards()
    fun navigateUp()
}
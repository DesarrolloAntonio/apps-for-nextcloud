package com.desarrollodroide.nextcloudapps.feature.deck.navigation

interface DeckNavigator {
    fun navigateToBoardDetail(boardId: Int)
    fun navigateToBoardDetails(boardId: Int)
    fun navigateToCardDetails(boardId: Int, cardId: Int)
    fun navigateToUpcomingCards()
    fun navigateUp()
}
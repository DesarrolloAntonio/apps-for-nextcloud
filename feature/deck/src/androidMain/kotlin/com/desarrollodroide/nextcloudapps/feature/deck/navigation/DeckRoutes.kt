package com.desarrollodroide.nextcloudapps.feature.deck.navigation

object DeckRoutes {
    const val GRAPH = "deck_graph"
    const val BOARDS = "deck_boards"
    const val BOARD_DETAILS = "deck_board_details/{boardId}"
    const val CARD_DETAILS = "deck_card_details/{boardId}/{cardId}"
    const val UPCOMING_CARDS = "deck_upcoming_cards"

    fun boardDetails(boardId: Int) = "deck_board_details/$boardId"
    fun cardDetails(boardId: Int, cardId: Int) = "deck_card_details/$boardId/$cardId"
}

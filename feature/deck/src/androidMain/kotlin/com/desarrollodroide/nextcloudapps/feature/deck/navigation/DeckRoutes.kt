package com.desarrollodroide.nextcloudapps.feature.deck.navigation

object DeckRoutes {
    const val GRAPH = "deck_graph"
    const val BOARDS = "deck_boards"
    const val BOARD_DETAILS = "deck_board_details/{boardId}"

    fun boardDetails(boardId: Int) = "deck_board_details/$boardId"
}

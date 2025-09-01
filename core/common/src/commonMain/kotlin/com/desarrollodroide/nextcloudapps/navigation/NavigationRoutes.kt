package com.desarrollodroide.nextcloudapps.navigation

object NavigationRoutes {
    object Login {
        const val graph = "login_graph"
        const val screen = "login_screen"
    }
    
    object Home {
        const val graph = "home_graph"
        const val screen = "home_screen"
    }
    
    object Profile {
        const val screen = "profile_screen"
    }
    
    object Settings {
        const val screen = "settings_screen"
    }
    
    object Deck {
        const val graph = "deck_graph"
        const val boards = "deck_boards"
        const val boardDetail = "deck_board/{boardId}"
        const val boardDetails = "deck_board_details/{boardId}"
        const val cardDetails = "deck_card_details/{cardId}"
        
        fun createBoardDetailRoute(boardId: Long) = "deck_board/$boardId"
        fun createBoardDetailsRoute(boardId: Long) = "deck_board_details/$boardId"
        fun createCardDetailsRoute(cardId: Long) = "deck_card_details/$cardId"
    }
}
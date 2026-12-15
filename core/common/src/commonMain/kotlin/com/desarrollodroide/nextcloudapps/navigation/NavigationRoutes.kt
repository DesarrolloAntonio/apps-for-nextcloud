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
    
    object Settings {
        const val screen = "settings_screen"

        /** *App Theme*: mode, screen background color and the nine palettes. */
        const val appTheme = "settings_app_theme"
    }
    
    object Deck {
        const val graph = "deck_graph"
        const val boards = "deck_boards"
        const val boardDetails = "deck_board_details/{boardId}"
        const val cardDetails = "deck_card_details/{boardId}/{cardId}"
        const val upcomingCards = "deck_upcoming_cards"

        fun createBoardDetailsRoute(boardId: Int) = "deck_board_details/$boardId"
        fun createCardDetailsRoute(boardId: Int, cardId: Int) = "deck_card_details/$boardId/$cardId"
    }
    
    object Bookmarks {
        const val graph = "bookmarks_graph"
        const val list = "bookmarks_list"
        const val folders = "bookmarks_folders"
    }

    object News {
        const val graph = "news_graph"
        const val feeds = "news_feeds"
    }

    object Notes {
        const val graph = "notes_graph"
        const val list = "notes_list"
    }
}
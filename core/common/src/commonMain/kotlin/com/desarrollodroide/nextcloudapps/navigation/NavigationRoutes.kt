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

        /** *App Theme*: modo, color del fondo de pantalla y las nueve paletas. */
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
        const val add = "bookmarks_add"
        const val edit = "bookmarks_edit/{bookmarkId}"
        const val folders = "bookmarks_folders"
        const val tags = "bookmarks_tags"

        fun createEditRoute(bookmarkId: Long) = "bookmarks_edit/$bookmarkId"
    }

    object Maps {
        const val graph = "maps_graph"
        const val list = "maps_list"
    }

    object News {
        const val graph = "news_graph"
        const val feeds = "news_feeds"
        const val articles = "news_articles"
        const val articleDetail = "news_article/{itemId}"

        fun createArticleDetailRoute(itemId: Long) = "news_article/$itemId"
    }

    object Notes {
        const val graph = "notes_graph"
        const val list = "notes_list"
    }
}
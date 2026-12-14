package com.desarrollodroide.nextcloudapps.feature.bookmarks.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import com.desarrollodroide.nextcloudapps.common.utils.openUrl
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.screens.BookmarksScreen
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.BookmarksViewModel
import com.desarrollodroide.nextcloudapps.navigation.NavigationRoutes
import org.koin.compose.viewmodel.koinViewModel

interface BookmarksNavigator {
    fun navigateUp()
}

fun NavGraphBuilder.bookmarksNavGraph(
    navigator: BookmarksNavigator
) {
    navigation(
        route = NavigationRoutes.Bookmarks.graph,
        startDestination = NavigationRoutes.Bookmarks.list
    ) {
        composable(route = NavigationRoutes.Bookmarks.list) {
            val viewModel = koinViewModel<BookmarksViewModel>()

            BookmarksScreen(
                viewModel = viewModel,
                onBookmarkClick = { bookmark ->
                    // Do NOT use uriHandler.openUri here. A bookmark URL is remote content: a bookmarklet
                    // (`javascript:...`) or another app's scheme would reach startActivity as is and crash the app.
                    // `openUrl` applies the http/https allowlist and catches ActivityNotFoundException.
                    bookmark.url?.let { url -> openUrl(url) }
                },
                onBackClick = navigator::navigateUp
            )
        }
    }
}

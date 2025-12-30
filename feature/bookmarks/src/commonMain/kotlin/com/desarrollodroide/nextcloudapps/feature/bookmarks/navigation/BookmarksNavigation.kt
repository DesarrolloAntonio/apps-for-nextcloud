package com.desarrollodroide.nextcloudapps.feature.bookmarks.navigation

import androidx.compose.ui.platform.LocalUriHandler
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.navArgument
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.screens.BookmarksListScreen
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.BookmarksViewModel
import com.desarrollodroide.nextcloudapps.navigation.NavigationRoutes
import org.koin.compose.viewmodel.koinViewModel

interface BookmarksNavigator {
    fun navigateToAdd()
    fun navigateToEdit(bookmarkId: Long)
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
            val uriHandler = LocalUriHandler.current

            BookmarksListScreen(
                viewModel = viewModel,
                onBookmarkClick = { bookmark ->
                    bookmark.url?.let { url ->
                        uriHandler.openUri(url)
                    }
                },
                onBackClick = navigator::navigateUp
            )
        }

        composable(route = NavigationRoutes.Bookmarks.add) {
            // TODO: Implement AddEditBookmarkScreen
        }

        composable(
            route = NavigationRoutes.Bookmarks.edit,
            arguments = listOf(
                navArgument("bookmarkId") {
                    type = NavType.LongType
                }
            )
        ) { navBackStackEntry ->
            val bookmarkId = navBackStackEntry.savedStateHandle.get<Long>("bookmarkId") ?: 0L
            // TODO: Implement AddEditBookmarkScreen with bookmarkId
        }
    }
}

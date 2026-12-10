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
                    // O5-P0-3: NO usar uriHandler.openUri aquí. La URL de un bookmark es
                    // contenido remoto: un bookmarklet (`javascript:...`) o un esquema de otra
                    // app llegaría tal cual a startActivity y tumbaría la app. `openUrl` aplica
                    // la allowlist http/https y captura ActivityNotFoundException.
                    bookmark.url?.let { url -> openUrl(url) }
                },
                onBackClick = navigator::navigateUp
            )
        }
    }
}

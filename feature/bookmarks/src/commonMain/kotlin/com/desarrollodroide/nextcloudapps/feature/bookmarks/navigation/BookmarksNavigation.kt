package com.desarrollodroide.nextcloudapps.feature.bookmarks.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.navArgument
import com.desarrollodroide.nextcloudapps.navigation.NavigationRoutes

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
            // TODO: Uncomment when BookmarksScreen is ready
            // BookmarksScreen(
            //     onNavigateToAdd = navigator::navigateToAdd,
            //     onNavigateToEdit = navigator::navigateToEdit
            // )
        }
        
        composable(route = NavigationRoutes.Bookmarks.add) {
            // TODO: Uncomment when AddEditBookmarkScreen is ready
            // AddEditBookmarkScreen(
            //     onNavigateBack = navigator::navigateUp
            // )
        }
        
        composable(
            route = NavigationRoutes.Bookmarks.edit,
            arguments = listOf(
                navArgument("bookmarkId") {
                    type = NavType.LongType
                }
            )
        ) { backStackEntry ->
            val bookmarkId = backStackEntry.savedStateHandle.get<Long>("bookmarkId") ?: 0L
            // TODO: Uncomment when AddEditBookmarkScreen is ready
            // AddEditBookmarkScreen(
            //     bookmarkId = bookmarkId,
            //     onNavigateBack = navigator::navigateUp
            // )
        }
    }
}

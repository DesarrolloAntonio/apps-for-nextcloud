package com.desarrollodroide.nextcloudapps.feature.home.ui.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import com.desarrollodroide.nextcloudapps.feature.home.model.NextcloudApp
import com.desarrollodroide.nextcloudapps.feature.home.ui.screens.HomeScreen

interface HomeNavigator {
    fun goToDeck()
    fun goToBookmarks()
    fun goToNews()
    fun goToNotes()
    fun goToSettings()
}

fun NavGraphBuilder.homeNavGraph(
    navigator: HomeNavigator
) {
    navigation(
        route = HomeRoutes.GRAPH,
        startDestination = HomeRoutes.SCREEN
    ) {
        composable(route = HomeRoutes.SCREEN) {
            HomeScreen(
                onAppClick = { app ->
                    when (app) {
                        NextcloudApp.DECK -> navigator.goToDeck()
                        NextcloudApp.BOOKMARKS -> navigator.goToBookmarks()
                        NextcloudApp.NEWS -> navigator.goToNews()
                        NextcloudApp.NOTES -> navigator.goToNotes()
                        // Home only shows the apps with `isAvailable`: the rest of the enum are the
                        // upcoming ones ("More apps · SOON") and cannot be opened yet.
                        else -> Unit
                    }
                },
                onSettingsClick = {
                    navigator.goToSettings()
                }
            )
        }
    }
}

package com.desarrollodroide.nextcloudapps.feature.home.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import com.desarrollodroide.nextcloudapps.feature.home.ui.models.NextcloudApp
import com.desarrollodroide.nextcloudapps.feature.home.ui.screens.HomeScreen

interface HomeNavigator {
    fun goToDeck()
    fun goToBookmarks()
    fun goToNews()
    fun goToNotes()
    fun goToTripbook()
    fun goToTasks()
    fun goToCospend()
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
                        NextcloudApp.TRIPBOOK -> navigator.goToTripbook()
                        NextcloudApp.TASKS -> navigator.goToTasks()
                        NextcloudApp.COSPEND -> navigator.goToCospend()
                    }
                },
                onSettingsClick = {
                    navigator.goToSettings()
                }
            )
        }
    }
}

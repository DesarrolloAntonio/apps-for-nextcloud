package com.desarrollodroide.nextcloudapps.feature.home.ui.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import com.desarrollodroide.nextcloudapps.feature.home.model.NextcloudApp
import com.desarrollodroide.nextcloudapps.feature.home.ui.screens.HomeScreen
import com.desarrollodroide.nextcloudapps.feature.settings.ui.screens.AppThemeRoute
import com.desarrollodroide.nextcloudapps.feature.settings.ui.screens.SettingsScreen
import com.desarrollodroide.nextcloudapps.feature.settings.viewmodel.SettingsViewModel
import com.desarrollodroide.nextcloudapps.navigation.NavigationRoutes
import org.koin.compose.viewmodel.koinViewModel

interface HomeNavigator {
    fun goToDeck()
    fun goToBookmarks()
    fun goToNews()
    fun goToNotes()
    fun goToSettings()
    fun goToAppTheme()
    fun goToLogin()
    fun goBack()
}

fun NavGraphBuilder.homeNavGraph(
    navigator: HomeNavigator
) {
    navigation(
        route = NavigationRoutes.Home.graph,
        startDestination = NavigationRoutes.Home.screen
    ) {
        composable(route = NavigationRoutes.Home.screen) {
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

        composable(route = NavigationRoutes.Settings.screen) {
            val viewModel = koinViewModel<SettingsViewModel>()
            SettingsScreen(
                viewModel = viewModel,
                onBackClick = navigator::goBack,
                onNavigateToLogin = navigator::goToLogin,
                onNavigateToAppTheme = navigator::goToAppTheme
            )
        }

        composable(route = NavigationRoutes.Settings.appTheme) {
            AppThemeRoute(
                viewModel = koinViewModel<SettingsViewModel>(),
                onBackClick = navigator::goBack
            )
        }
    }
}

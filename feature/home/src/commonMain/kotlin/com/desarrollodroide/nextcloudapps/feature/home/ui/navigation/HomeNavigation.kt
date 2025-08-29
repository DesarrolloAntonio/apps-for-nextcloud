package com.desarrollodroide.nextcloudapps.feature.home.ui.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import com.desarrollodroide.nextcloudapps.feature.home.model.NextcloudApp
import com.desarrollodroide.nextcloudapps.feature.home.ui.screens.HomeScreen
import com.desarrollodroide.nextcloudapps.feature.home.ui.screens.ProfileScreen
import com.desarrollodroide.nextcloudapps.feature.settings.ui.screens.SettingsScreen
import com.desarrollodroide.nextcloudapps.feature.settings.viewmodel.SettingsViewModel
import com.desarrollodroide.nextcloudapps.navigation.NavigationRoutes
import org.koin.compose.viewmodel.koinViewModel

interface HomeNavigator {
    fun goToDeck()
    fun goToProfile()
    fun goToSettings()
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
                        else -> {
                            // TODO: Handle other apps
                        }
                    }
                },
                onSettingsClick = {
                    navigator.goToSettings()
                },
                onProfileClick = {
                    navigator.goToProfile()
                },
                onLogoutRequest = {
                    // Not used currently, logout is handled in ProfileScreen
                }
            )
        }
        
        composable(route = NavigationRoutes.Profile.screen) {
            ProfileScreen(
                onNavigateToLogin = navigator::goToLogin,
                onBackClick = navigator::goBack
            )
        }
        
        composable(route = NavigationRoutes.Settings.screen) {
            val viewModel = koinViewModel<SettingsViewModel>()
            SettingsScreen(
                viewModel = viewModel,
                onBackClick = navigator::goBack,
                onNavigateToLogin = navigator::goToLogin
            )
        }
    }
}

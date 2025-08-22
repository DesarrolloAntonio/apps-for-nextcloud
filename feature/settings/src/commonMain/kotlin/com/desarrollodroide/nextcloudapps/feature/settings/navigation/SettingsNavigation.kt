package com.desarrollodroide.nextcloudapps.feature.settings.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.desarrollodroide.nextcloudapps.navigation.NavigationRoutes

interface SettingsNavigator {
    fun navigateUp()
}

fun NavGraphBuilder.settingsNavGraph(
    navigator: SettingsNavigator
) {
    composable(route = NavigationRoutes.Settings.screen) {
        // TODO: Uncomment when SettingsScreen is ready
        // SettingsScreen(
        //     onBackClick = navigator::navigateUp
        // )
    }
}

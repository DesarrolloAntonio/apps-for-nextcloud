package com.desarrollodroide.nextcloudapps.feature.settings.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.desarrollodroide.nextcloudapps.navigation.NavigationRoutes

/**
 * @deprecated Settings navigation is now handled within HomeNavigation
 * This file is kept for reference but not used
 */
@Deprecated("Settings is now part of HomeNavigation", level = DeprecationLevel.WARNING)
interface SettingsNavigator {
    fun navigateUp()
}

/**
 * @deprecated Settings navigation is now handled within HomeNavigation
 * This function is kept for reference but not used
 */
@Deprecated("Settings is now part of HomeNavigation", level = DeprecationLevel.WARNING)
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

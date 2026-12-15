package com.desarrollodroide.nextcloudapps.feature.settings.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.desarrollodroide.nextcloudapps.feature.settings.ui.screens.AppThemeRoute
import com.desarrollodroide.nextcloudapps.feature.settings.ui.screens.SettingsScreen
import com.desarrollodroide.nextcloudapps.feature.settings.viewmodel.SettingsViewModel
import org.koin.compose.viewmodel.koinViewModel

interface SettingsNavigator {
    fun goToAppTheme()
    fun goToLogin()
    fun goBack()
}

fun NavGraphBuilder.settingsNavGraph(
    navigator: SettingsNavigator
) {
    composable(route = SettingsRoutes.SCREEN) {
        SettingsScreen(
            viewModel = koinViewModel<SettingsViewModel>(),
            onBackClick = navigator::goBack,
            onNavigateToLogin = navigator::goToLogin,
            onNavigateToAppTheme = navigator::goToAppTheme
        )
    }

    composable(route = SettingsRoutes.APP_THEME) {
        AppThemeRoute(
            viewModel = koinViewModel<SettingsViewModel>(),
            onBackClick = navigator::goBack
        )
    }
}

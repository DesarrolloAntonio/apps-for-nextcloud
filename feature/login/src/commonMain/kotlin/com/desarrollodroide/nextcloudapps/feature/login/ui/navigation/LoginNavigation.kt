package com.desarrollodroide.nextcloudapps.feature.login.ui.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import com.desarrollodroide.nextcloudapps.feature.login.ui.screen.LoginScreenRoute
import com.desarrollodroide.nextcloudapps.navigation.NavigationRoutes

interface LoginNavigator {
    fun goToHome()
    fun goBack()
}

fun NavGraphBuilder.loginNavGraph(
    navigator: LoginNavigator,
    onLogoutCallback: ((() -> Unit) -> Unit)?
) {
    navigation(
        route = NavigationRoutes.Login.graph,
        startDestination = NavigationRoutes.Login.screen
    ) {
        composable(route = NavigationRoutes.Login.screen) {
            LoginScreenRoute(
                navigator = navigator,
                onLogoutCallback = onLogoutCallback
            )
        }
    }
}

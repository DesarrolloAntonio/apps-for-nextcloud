package com.desarrollodroide.nextcloudapps.feature.login.ui.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import com.desarrollodroide.nextcloudapps.feature.login.ui.screen.LoginScreenRoute

interface LoginNavigator {
    fun goToHome()
    fun goBack()
}

fun NavGraphBuilder.loginNavGraph(
    navigator: LoginNavigator
) {
    navigation(
        route = LoginRoutes.GRAPH,
        startDestination = LoginRoutes.SCREEN
    ) {
        composable(route = LoginRoutes.SCREEN) {
            LoginScreenRoute(
                navigator = navigator
            )
        }
    }
}

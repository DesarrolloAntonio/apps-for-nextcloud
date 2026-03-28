package com.desarrollodroide.nextcloudapps.feature.maps.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import com.desarrollodroide.nextcloudapps.feature.maps.ui.screens.MapsScreen
import com.desarrollodroide.nextcloudapps.feature.maps.viewmodel.MapsViewModel
import com.desarrollodroide.nextcloudapps.navigation.NavigationRoutes
import org.koin.compose.viewmodel.koinViewModel

interface MapsNavigator {
    fun navigateUp()
}

fun NavGraphBuilder.mapsNavGraph(
    navigator: MapsNavigator
) {
    navigation(
        route = NavigationRoutes.Maps.graph,
        startDestination = NavigationRoutes.Maps.list
    ) {
        composable(route = NavigationRoutes.Maps.list) {
            val viewModel = koinViewModel<MapsViewModel>()
            MapsScreen(
                viewModel = viewModel,
                onBackClick = navigator::navigateUp
            )
        }
    }
}

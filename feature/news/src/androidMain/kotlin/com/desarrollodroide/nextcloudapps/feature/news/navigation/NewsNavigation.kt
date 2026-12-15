package com.desarrollodroide.nextcloudapps.feature.news.navigation

import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive.NewsAdaptiveScreen
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiAction
import com.desarrollodroide.nextcloudapps.feature.news.viewmodel.NewsViewModel
import org.koin.compose.koinInject

interface NewsNavigator {
    fun navigateUp()
}

fun NavGraphBuilder.newsNavGraph(
    navigator: NewsNavigator
) {
    navigation(
        route = NewsRoutes.GRAPH,
        startDestination = NewsRoutes.FEEDS
    ) {
        // Main adaptive screen that handles all internal navigation
        composable(route = NewsRoutes.FEEDS) {
            val viewModel: NewsViewModel = koinInject()

            // Push pending changes every time this screen enters composition
            // (ViewModel is a singleton, so init only runs once)
            LaunchedEffect(Unit) {
                viewModel.onAction(NewsUiAction.OnScreenResumed)
            }

            NewsAdaptiveScreen(
                viewModel = viewModel,
                onBackClick = navigator::navigateUp
            )
        }
    }
}

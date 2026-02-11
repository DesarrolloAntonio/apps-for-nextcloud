package com.desarrollodroide.nextcloudapps.feature.news.navigation

import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import com.desarrollodroide.nextcloudapps.feature.news.ui.NewsMainScreen
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiAction
import com.desarrollodroide.nextcloudapps.feature.news.viewmodel.NewsViewModel
import com.desarrollodroide.nextcloudapps.navigation.NavigationRoutes
import org.koin.compose.koinInject

/**
 * Simplified navigator interface for News navigation.
 * The adaptive layout handles internal navigation automatically.
 */
interface NewsNavigator {
    fun navigateUp()
}

/**
 * Navigation graph for News with adaptive layout support.
 * Uses NewsMainScreen which automatically adapts:
 * - On tablets: Shows list-detail layout with feeds/articles and detail side by side
 * - On phones: Full-screen navigation handled by Material 3 Adaptive
 *
 * @param navigator The NewsNavigator for handling navigation actions
 */
fun NavGraphBuilder.newsNavGraph(
    navigator: NewsNavigator
) {
    navigation(
        route = NavigationRoutes.News.graph,
        startDestination = NavigationRoutes.News.feeds
    ) {
        // Main adaptive screen that handles all internal navigation
        composable(route = NavigationRoutes.News.feeds) {
            val viewModel: NewsViewModel = koinInject()

            // Push pending changes every time this screen enters composition
            // (ViewModel is a singleton, so init only runs once)
            LaunchedEffect(Unit) {
                viewModel.onAction(NewsUiAction.OnScreenResumed)
            }

            NewsMainScreen(
                viewModel = viewModel,
                onBackClick = navigator::navigateUp
            )
        }
    }
}

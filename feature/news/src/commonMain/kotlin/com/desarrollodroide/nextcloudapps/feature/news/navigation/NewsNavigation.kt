package com.desarrollodroide.nextcloudapps.feature.news.navigation

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.navArgument
import com.desarrollodroide.nextcloudapps.feature.news.ui.screens.NewsDetailScreen
import com.desarrollodroide.nextcloudapps.feature.news.ui.screens.NewsFeedsScreen
import com.desarrollodroide.nextcloudapps.feature.news.ui.screens.NewsListScreen
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiAction
import com.desarrollodroide.nextcloudapps.feature.news.viewmodel.NewsViewModel
import com.desarrollodroide.nextcloudapps.navigation.NavigationRoutes
import org.koin.compose.koinInject

interface NewsNavigator {
    fun navigateToArticles()
    fun navigateToArticleDetail(itemId: Long)
    fun navigateUp()
}

fun NavGraphBuilder.newsNavGraph(
    navigator: NewsNavigator
) {
    navigation(
        route = NavigationRoutes.News.graph,
        startDestination = NavigationRoutes.News.feeds
    ) {
        composable(route = NavigationRoutes.News.feeds) {
            val viewModel: NewsViewModel = koinInject()
            val uiState by viewModel.uiState.collectAsState()

            NewsFeedsScreen(
                uiState = uiState,
                onAction = viewModel::onAction,
                onFeedClick = { feed ->
                    viewModel.onAction(NewsUiAction.SelectFeed(feed))
                    navigator.navigateToArticles()
                },
                onFolderClick = { folder ->
                    viewModel.onAction(NewsUiAction.SelectFolder(folder))
                    navigator.navigateToArticles()
                },
                onAllArticlesClick = {
                    viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.ALL))
                    viewModel.onAction(NewsUiAction.ClearSelection)
                    navigator.navigateToArticles()
                },
                onUnreadClick = {
                    viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.UNREAD))
                    navigator.navigateToArticles()
                },
                onStarredClick = {
                    viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.STARRED))
                    navigator.navigateToArticles()
                },
                onBackClick = navigator::navigateUp
            )
        }

        composable(route = NavigationRoutes.News.articles) {
            val viewModel: NewsViewModel = koinInject()
            val uiState by viewModel.uiState.collectAsState()

            NewsListScreen(
                uiState = uiState,
                onAction = viewModel::onAction,
                onItemClick = { item ->
                    viewModel.onAction(NewsUiAction.SelectItem(item))
                    navigator.navigateToArticleDetail(item.id)
                },
                onBackClick = navigator::navigateUp
            )
        }

        composable(
            route = NavigationRoutes.News.articleDetail,
            arguments = listOf(
                navArgument("itemId") {
                    type = NavType.LongType
                }
            )
        ) { navBackStackEntry ->
            val viewModel: NewsViewModel = koinInject()
            val uiState by viewModel.uiState.collectAsState()

            val itemId = navBackStackEntry.savedStateHandle.get<Long>("itemId") ?: 0L
            val item = uiState.selectedItem ?: uiState.items.find { it.id == itemId }
            val feed = item?.let { uiState.feeds.find { f -> f.id == it.feedId } }

            item?.let {
                NewsDetailScreen(
                    item = it,
                    feedTitle = feed?.title,
                    onBackClick = navigator::navigateUp,
                    onToggleRead = {
                        viewModel.onAction(NewsUiAction.ToggleItemRead(it.id, !it.unread))
                    },
                    onToggleStarred = {
                        viewModel.onAction(NewsUiAction.ToggleItemStarred(it.id, it.starred))
                    }
                )
            }
        }
    }
}

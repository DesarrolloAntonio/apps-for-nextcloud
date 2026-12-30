package com.desarrollodroide.nextcloudapps.feature.tasks.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.adaptive.TasksAdaptiveScreen
import com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel.TaskListsViewModel
import com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel.TasksViewModel
import org.koin.compose.viewmodel.koinViewModel

interface TasksNavigator {
    fun navigateUp()
}

fun NavGraphBuilder.tasksNavGraph(
    navigator: TasksNavigator
) {
    navigation(
        route = TasksRoutes.GRAPH,
        startDestination = TasksRoutes.HOME
    ) {
        composable(route = TasksRoutes.HOME) {
            TasksAdaptiveScreen(
                viewModel = koinViewModel<TasksViewModel>(),
                listsViewModel = koinViewModel<TaskListsViewModel>(),
                onBackClick = navigator::navigateUp
            )
        }
    }
}

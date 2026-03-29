package com.desarrollodroide.nextcloudapps.feature.notes.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import com.desarrollodroide.nextcloudapps.feature.notes.ui.screens.NotesScreen
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.NotesViewModel
import com.desarrollodroide.nextcloudapps.navigation.NavigationRoutes
import org.koin.compose.viewmodel.koinViewModel

interface NotesNavigator {
    fun navigateUp()
}

fun NavGraphBuilder.notesNavGraph(
    navigator: NotesNavigator
) {
    navigation(
        route = NavigationRoutes.Notes.graph,
        startDestination = NavigationRoutes.Notes.list
    ) {
        composable(route = NavigationRoutes.Notes.list) {
            val viewModel = koinViewModel<NotesViewModel>()

            NotesScreen(
                viewModel = viewModel,
                onBackClick = navigator::navigateUp
            )
        }
    }
}

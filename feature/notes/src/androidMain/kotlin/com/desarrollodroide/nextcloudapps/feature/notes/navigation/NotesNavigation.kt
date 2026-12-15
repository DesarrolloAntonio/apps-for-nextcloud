package com.desarrollodroide.nextcloudapps.feature.notes.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive.NotesAdaptiveScreen
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.NotesViewModel
import org.koin.compose.viewmodel.koinViewModel

interface NotesNavigator {
    fun navigateUp()
}

fun NavGraphBuilder.notesNavGraph(
    navigator: NotesNavigator
) {
    navigation(
        route = NotesRoutes.GRAPH,
        startDestination = NotesRoutes.LIST
    ) {
        composable(route = NotesRoutes.LIST) {
            val viewModel = koinViewModel<NotesViewModel>()

            NotesAdaptiveScreen(
                viewModel = viewModel,
                onBackClick = navigator::navigateUp
            )
        }
    }
}

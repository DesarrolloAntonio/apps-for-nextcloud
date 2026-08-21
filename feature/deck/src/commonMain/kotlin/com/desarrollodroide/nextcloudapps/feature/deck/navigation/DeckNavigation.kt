package com.desarrollodroide.nextcloudapps.feature.deck.navigation

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.navArgument
import com.desarrollodroide.nextcloudapps.feature.deck.ui.DeckBoardsScreen
import com.desarrollodroide.nextcloudapps.feature.deck.ui.screens.BoardDetailsScreen
import com.desarrollodroide.nextcloudapps.feature.deck.ui.screens.CardDetailsScreen
import com.desarrollodroide.nextcloudapps.feature.deck.ui.screens.UpcomingCardsScreen
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardsListViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.UpcomingCardsViewModel
import com.desarrollodroide.nextcloudapps.navigation.NavigationRoutes
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

fun NavGraphBuilder.deckNavGraph(
    navigator: DeckNavigator
) {
    navigation(
        startDestination = NavigationRoutes.Deck.boards,
        route = NavigationRoutes.Deck.graph
    ) {
        // Main boards screen - uses adaptive layout on Android tablets
        composable(NavigationRoutes.Deck.boards) {
            val viewModel: BoardsListViewModel = koinInject()

            DeckBoardsScreen(
                viewModel = viewModel,
                // Android abre el tablero por su cuenta (DeckAdaptiveScreen); este callback
                // no se llega a invocar en ninguna plataforma. Ver la nota de abajo.
                onBoardClick = { },
                onBackClick = {
                    navigator.navigateUp()
                },
                onBoardDetailsClick = { boardId ->
                    navigator.navigateToBoardDetails(boardId)
                },
                onUpcomingCardsClick = {
                    navigator.navigateToUpcomingCards()
                },
                onNavigateToCardDetails = { boardId, cardId ->
                    navigator.navigateToCardDetails(boardId, cardId)
                }
            )
        }
        
        // La ruta `boardDetail` vivía aquí, con `BoardWorkspaceScreen`. Borrada el 2026-08-10:
        // era **inalcanzable**. Compilaba y estaba enganchada al grafo, pero el único camino para
        // llegar era `onBoardClick` de `DeckBoardsScreen`… y el `actual` de Android
        // (`DeckBoardsScreen.android.kt`) se lo come sin usarlo — el tablero lo abre
        // `DeckAdaptiveScreen` con su propio navigator. El de iOS es un stub vacío. Con ella se van
        // `navigateToBoardDetail`, `createBoardDetailRoute` y la constante `boardDetail`.

        composable(
            route = NavigationRoutes.Deck.boardDetails,
            arguments = listOf(
                navArgument("boardId") { type = NavType.IntType }
            )
        ) { navBackStackEntry ->
            val boardId = navBackStackEntry.savedStateHandle.get<Int>("boardId") ?: 0

            val viewModel: BoardsListViewModel = koinInject()

            LaunchedEffect(boardId) {
                viewModel.selectBoard(boardId)
            }

            val uiState = viewModel.uiState.collectAsState()
            val board = uiState.value.selectedBoard
                ?: uiState.value.boards.find { it.id == boardId }

            if (board != null) {
                BoardDetailsScreen(
                    board = board,
                    onBackClick = {
                        navigator.navigateUp()
                    }
                )
            }
        }

        composable(
            route = NavigationRoutes.Deck.cardDetails,
            arguments = listOf(
                navArgument("boardId") { type = NavType.IntType },
                navArgument("cardId") { type = NavType.IntType }
            )
        ) { navBackStackEntry ->
            val boardId = navBackStackEntry.savedStateHandle.get<Int>("boardId") ?: 0
            val cardId = navBackStackEntry.savedStateHandle.get<Int>("cardId") ?: 0

            val viewModel: BoardContentViewModel = koinInject()

            LaunchedEffect(boardId) {
                viewModel.loadBoard(boardId)
            }

            CardDetailsScreen(
                cardId = cardId,
                viewModel = viewModel,
                onBackClick = {
                    navigator.navigateUp()
                }
            )
        }

        composable(NavigationRoutes.Deck.upcomingCards) {
            val viewModel: UpcomingCardsViewModel = koinViewModel()

            UpcomingCardsScreen(
                viewModel = viewModel,
                onBackClick = {
                    navigator.navigateUp()
                },
                onCardClick = { boardId, cardId ->
                    navigator.navigateToCardDetails(boardId, cardId)
                }
            )
        }
    }
}
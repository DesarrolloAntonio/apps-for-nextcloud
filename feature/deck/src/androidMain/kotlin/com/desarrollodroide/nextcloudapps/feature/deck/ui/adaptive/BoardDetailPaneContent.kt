package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.activity.compose.BackHandler
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel

/**
 * Content for the detail pane in the adaptive layout.
 * Contains a NavHost for navigating between BoardWorkspace and CardDetails.
 *
 * @param boardId The ID of the board to display
 * @param boardContentViewModel ViewModel for board content
 * @param onBackToList Callback when navigating back to the list (on compact screens)
 * @param isExpanded Whether the layout is in expanded mode (tablet with both panes visible)
 */
@Composable
fun BoardDetailPaneContent(
    boardId: Int,
    boardContentViewModel: BoardContentViewModel,
    onBackToList: () -> Unit,
    isExpanded: Boolean = false,
    onBoardDetailsClick: ((Int) -> Unit)? = null,
    /**
     * La tarjeta abierta, o null si se está viendo el tablero.
     *
     * QA-A5-15: la tarjeta abierta vivía **sólo** en este `NavHost` interno, y al girar el teléfono
     * en horizontal pasa de 840 dp → el tablero se va a dos paneles, este composable se recrea en
     * otro sitio y el `NavHost` vuelve a «workspace»: el usuario acababa mirando el tablero, con la
     * descripción a medio escribir por el camino. Ahora el id lo guarda quien sí sobrevive a la
     * recreación (`rememberSaveable` en la pantalla adaptativa) y aquí sólo se obedece.
     */
    openCardId: Int? = null,
    onOpenCard: (Int) -> Unit = {},
    onCloseCard: () -> Unit = {}
) {
    val detailNavController = rememberNavController()

    // Load board data and reset navigation when board changes
    LaunchedEffect(boardId) {
        boardContentViewModel.loadBoard(boardId)
        // Reset navigation when the board changes
        detailNavController.popBackStack(
            route = "workspace",
            inclusive = false
        )
    }

    // El destino sigue a `openCardId`, también cuando llega ya puesto tras una recreación.
    LaunchedEffect(openCardId) {
        if (openCardId != null) {
            if (detailNavController.currentDestination?.route != "card/{cardId}") {
                detailNavController.navigate("card/$openCardId")
            }
        } else {
            detailNavController.popBackStack(route = "workspace", inclusive = false)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        NavHost(
            navController = detailNavController,
            startDestination = "workspace"
        ) {
            composable("workspace") {
                BoardWorkspacePaneContent(
                    boardId = boardId,
                    viewModel = boardContentViewModel,
                    onCardClick = { cardId -> onOpenCard(cardId) },
                    // Only show back button in compact mode (phones), not in expanded mode (tablets)
                    onBackClick = if (isExpanded) null else onBackToList,
                    onBoardDetailsClick = onBoardDetailsClick?.let { open -> { open(boardId) } }
                )
            }

            composable(
                route = "card/{cardId}",
                arguments = listOf(navArgument("cardId") { type = NavType.IntType })
            ) { backStackEntry ->
                val cardId = backStackEntry.arguments?.getInt("cardId") ?: 0
                // QA17-03-05: el Atrás del sistema lo resolvía el NavHost interno sin pasar por
                // `onCloseCard`, así que `openCardId` se quedaba con esta tarjeta. Tocarla otra vez
                // ponía el mismo valor, el efecto de arriba no volvía a correr y **no se abría nada**
                // (medido en el emulador). Y ese id viejo se colaba al abrir otro tablero.
                BackHandler { onCloseCard() }
                CardDetailsPaneContent(
                    cardId = cardId,
                    viewModel = boardContentViewModel,
                    onBackClick = { onCloseCard() }
                )
            }
        }
    }
}

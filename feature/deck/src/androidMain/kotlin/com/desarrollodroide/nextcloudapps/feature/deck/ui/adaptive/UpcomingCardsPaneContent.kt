package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.UpcomingCardsContent
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.UpcomingCardsViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * Content for the Upcoming Cards in the detail pane of the adaptive layout.
 * Displays categorized cards with due dates in a collapsible list format.
 * Contains internal navigation to CardDetails.
 *
 * @param viewModel ViewModel for upcoming cards
 * @param onBackClick Callback when navigating back (only shown on phones)
 * @param isExpanded Whether the layout is in expanded mode (tablet with both panes visible)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpcomingCardsPaneContent(
    viewModel: UpcomingCardsViewModel,
    onBackClick: (() -> Unit)?,
    isExpanded: Boolean = false
) {
    val detailNavController = rememberNavController()

    NavHost(
        navController = detailNavController,
        startDestination = "upcoming"
    ) {
        composable("upcoming") {
            UpcomingCardsListContent(
                viewModel = viewModel,
                onBackClick = onBackClick,
                onCardClick = { boardId, cardId ->
                    detailNavController.navigate("card/$boardId/$cardId")
                }
            )
        }

        composable(
            route = "card/{boardId}/{cardId}",
            arguments = listOf(
                navArgument("boardId") { type = NavType.IntType },
                navArgument("cardId") { type = NavType.IntType }
            )
        ) { backStackEntry ->
            val boardId = backStackEntry.arguments?.getInt("boardId") ?: 0
            val cardId = backStackEntry.arguments?.getInt("cardId") ?: 0

            // Get a BoardContentViewModel to load the board and card details
            val boardContentViewModel: BoardContentViewModel = koinInject()

            // Load the board data when navigating to card details
            LaunchedEffect(boardId) {
                boardContentViewModel.loadBoard(boardId)
            }

            CardDetailsPaneContent(
                cardId = cardId,
                viewModel = boardContentViewModel,
                onBackClick = { detailNavController.popBackStack() }
            )
        }
    }
}

/**
 * Internal content showing the list of upcoming cards.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UpcomingCardsListContent(
    viewModel: UpcomingCardsViewModel,
    onBackClick: (() -> Unit)?,
    onCardClick: (boardId: Int, cardId: Int) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val networkSession: NextcloudNetworkSession = koinInject()
    val sessionInfo = remember { networkSession.getSessionInfo() }
    val coroutineScope = rememberCoroutineScope()

    val backdropBlur = rememberBackdropBlurState()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                BackdropBlurTopBar(state = backdropBlur) {
                    TopAppBar(
                        title = {
                            Text(
                                text = "Upcoming cards",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        },
                        navigationIcon = {
                            if (onBackClick != null) {
                                FilledIconButton(
                                    onClick = onBackClick,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                        contentDescription = "Back"
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent,
                            scrolledContainerColor = Color.Transparent
                        )
                    )
                }
            }
        ) { paddingValues ->
            val topInset = paddingValues.calculateTopPadding()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = if (backdropBlur.isSupported) 0.dp else topInset)
                    .backdropBlurSource(backdropBlur)
            ) {
                UpcomingCardsContent(
                    uiState = uiState,
                    authHeader = networkSession.getAuthHeader(),
                    serverUrl = sessionInfo.baseUrl,
                    topPadding = if (backdropBlur.isSupported) topInset else 0.dp,
                    onCardClick = { card ->
                        coroutineScope.launch {
                            val boardId = viewModel.getBoardIdForStack(card.stackId)
                            onCardClick(boardId, card.id)
                        }
                    },
                    onToggleSection = { category ->
                        viewModel.toggleSection(category)
                    }
                )
            }
        }
    }
}

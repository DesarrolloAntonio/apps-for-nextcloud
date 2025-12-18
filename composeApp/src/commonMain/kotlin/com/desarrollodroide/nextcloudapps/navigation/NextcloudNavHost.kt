package com.desarrollodroide.nextcloudapps.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.desarrollodroide.nextcloudapps.feature.deck.navigation.DeckNavigator
import com.desarrollodroide.nextcloudapps.feature.login.ui.navigation.LoginNavigator
import com.desarrollodroide.nextcloudapps.feature.login.ui.navigation.loginNavGraph
import com.desarrollodroide.nextcloudapps.feature.home.ui.navigation.HomeNavigator
import com.desarrollodroide.nextcloudapps.feature.home.ui.navigation.homeNavGraph
import com.desarrollodroide.nextcloudapps.feature.deck.navigation.deckNavGraph
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import org.koin.compose.koinInject

@Composable
fun NextcloudNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    sessionUseCase: SessionUseCase = koinInject()
) {
    // Check if there's a saved session to determine start destination
    val startDestination by produceState<String?>(initialValue = null) {
        val session = sessionUseCase.getCurrentSession()
        value = if (session != null) {
            NavigationRoutes.Home.graph
        } else {
            NavigationRoutes.Login.graph
        }
    }

    // Don't render until we know the start destination
    if (startDestination == null) return

    val loginNavigator = object : LoginNavigator {
        override fun goToHome() {
            navController.navigate(NavigationRoutes.Home.graph) {
                popUpTo(NavigationRoutes.Login.graph) { inclusive = true }
            }
        }
        
        override fun goBack() {
            navController.popBackStack()
        }
    }
    
    val homeNavigator = object : HomeNavigator {
        override fun goToDeck() {
            navController.navigate(NavigationRoutes.Deck.graph)
        }
        
        override fun goToProfile() {
            navController.navigate(NavigationRoutes.Profile.screen)
        }
        
        override fun goToSettings() {
            navController.navigate(NavigationRoutes.Settings.screen)
        }
        
        override fun goToLogin() {
            navController.navigate(NavigationRoutes.Login.graph) {
                popUpTo(0) { inclusive = true }
            }
        }
        
        override fun goBack() {
            navController.popBackStack()
        }
    }
    
    val deckNavigator = object : DeckNavigator {
        override fun navigateToBoardDetail(boardId: Int) {
            navController.navigate(NavigationRoutes.Deck.createBoardDetailRoute(boardId))
        }

        override fun navigateToBoardDetails(boardId: Int) {
            navController.navigate(NavigationRoutes.Deck.createBoardDetailsRoute(boardId))
        }

        override fun navigateToCardDetails(boardId: Int, cardId: Int) {
            navController.navigate(NavigationRoutes.Deck.createCardDetailsRoute(boardId, cardId))
        }

        override fun navigateToUpcomingCards() {
            navController.navigate(NavigationRoutes.Deck.upcomingCards)
        }

        override fun navigateUp() {
            navController.navigateUp()
        }
    }
    
    NavHost(
        modifier = modifier,
        navController = navController,
        startDestination = startDestination!!
    ) {
        loginNavGraph(
            navigator = loginNavigator
        )
        
        homeNavGraph(
            navigator = homeNavigator
        )
        
        deckNavGraph(
            navigator = deckNavigator
        )
    }
}

package com.desarrollodroide.nextcloudapps.navigation

import androidx.compose.runtime.Composable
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

@Composable
fun NextcloudNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController()
) {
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
        startDestination = NavigationRoutes.Login.graph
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

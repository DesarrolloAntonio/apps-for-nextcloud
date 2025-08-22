package com.desarrollodroide.nextcloudapps.navigation

import androidx.compose.runtime.*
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
    var logoutAction: (() -> Unit)? by remember { mutableStateOf(null) }
    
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
            navController.navigate("profile")
        }
        
        override fun goToSettings() {
            navController.navigate("settings")
        }
        
        override fun goToLogin() {
            navController.navigate(NavigationRoutes.Login.graph) {
                popUpTo(0) { inclusive = true }
            }
        }
    }
    
    val deckNavigator = object : DeckNavigator {
        override fun navigateToBoardDetail(boardId: Long) {
            navController.navigate("deck/board/$boardId")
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
            navigator = loginNavigator,
            onLogoutCallback = { callback ->
                logoutAction = callback
            }
        )
        
        homeNavGraph(
            navigator = homeNavigator,
            onLogoutAction = logoutAction
        )
        
        deckNavGraph(
            navigator = deckNavigator
        )
    }
}

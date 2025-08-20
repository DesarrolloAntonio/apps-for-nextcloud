package com.desarrollodroide.nextcloudapps.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.desarrollodroide.nextcloudapps.home.ui.AppsGridScreen
import com.desarrollodroide.nextcloudapps.home.model.NextcloudApp
import com.desarrollodroide.nextcloudapps.feature.login.ui.navigation.LoginNavigator
import com.desarrollodroide.nextcloudapps.feature.login.ui.screen.LoginScreenRoute
import org.koin.compose.koinInject

@Composable
fun NextcloudNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController()
) {
    NavHost(
        navController = navController,
        startDestination = "login",
        modifier = modifier
    ) {
            // Login
            composable("login") {
                val loginNavigator = object : LoginNavigator {
                    override fun goToHome() {
                        navController.navigate("home") {
                            popUpTo("login") { inclusive = true }
                        }
                    }
                    override fun goBack() {
                        navController.popBackStack()
                    }
                }
                LoginScreenRoute(
                    viewModel = koinInject(),
                    navigator = loginNavigator
                )
            }
            
            // Home - Apps Grid
            composable("home") {
                AppsGridScreen(
                    onAppClick = { app ->
                        navController.navigate(app.route)
                    },
                    onSettingsClick = {
                        navController.navigate("settings")
                    },
                    onProfileClick = {
                        navController.navigate("profile")
                    }
                )
            }

            // Deck App
            composable("deck") {
//                DeckBoardsScreen(
//                    onBoardClick = { boardId ->
//                        navController.navigate("deck/board/$boardId")
//                    }
//                )
            }

            composable("deck/board/{boardId}") { backStackEntry ->
                //val boardId = backStackEntry.arguments?.getString("boardId")?.toLongOrNull() ?: 0L
                // DeckBoardDetailScreen(boardId = boardId)
            }

            // Bookmarks App
            composable("bookmarks") {
//                BookmarksScreen(
//                    onNavigateToAdd = {
//                        navController.navigate("bookmarks/add")
//                    },
//                    onNavigateToEdit = { bookmarkId ->
//                        navController.navigate("bookmarks/edit/$bookmarkId")
//                    }
//                )
            }

            composable("bookmarks/add") {
//                AddEditBookmarkScreen(
//                    onNavigateBack = {
//                        navController.popBackStack()
//                    }
//                )
            }

            composable("bookmarks/edit/{bookmarkId}") { backStackEntry ->
//                val bookmarkId = backStackEntry.arguments?.getString("bookmarkId")?.toLongOrNull()
//                AddEditBookmarkScreen(
//                    onNavigateBack = {
//                        navController.popBackStack()
//                    }
//                )
            }

            // Settings
            composable("settings") {
                // SettingsScreen()
            }

            // Profile
            composable("profile") {
                // ProfileScreen()
            }

            // Coming Soon apps - show placeholder
            NextcloudApp.entries.filter { it.isComingSoon }.forEach { app ->
                composable(app.route) {
                    ComingSoonScreen(
                        appName = app.displayName,
                        onBack = {
                            navController.popBackStack()
                        }
                    )
                }
            }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComingSoonScreen(
    appName: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(appName) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Build,
                    contentDescription = null,
                    modifier = Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "$appName is coming soon!",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "We're working hard to bring you this feature",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

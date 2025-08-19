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
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.desarrollodroide.nextcloudapps.home.ui.AppSwitcherBottomBar
import com.desarrollodroide.nextcloudapps.home.ui.AppsGridScreen
import com.desarrollodroide.nextcloudapps.home.model.NextcloudApp

@Composable
fun NextcloudNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController()
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    // Determine which app is currently selected based on route
    val currentApp = when {
        currentRoute?.startsWith("deck") == true -> NextcloudApp.DECK
        currentRoute?.startsWith("bookmarks") == true -> NextcloudApp.BOOKMARKS
        else -> null
    }

    // Show bottom bar only for main app screens
    val showBottomBar = currentApp != null && currentRoute in listOf(
        "deck",
        "bookmarks",
        "notes",
        "tasks"
    )

    Scaffold(
        modifier = modifier,
        bottomBar = {
            if (showBottomBar && currentApp != null) {
                AppSwitcherBottomBar(
                    currentApp = currentApp,
                    onAppClick = { app ->
                        navController.navigate(app.route) {
                            popUpTo("home") { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
        }
    ) { paddingValues ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(paddingValues)
        ) {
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

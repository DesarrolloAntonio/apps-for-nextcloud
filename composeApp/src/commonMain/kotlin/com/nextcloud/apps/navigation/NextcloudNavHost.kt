//package com.nextcloud.apps.navigation
//
//import androidx.compose.foundation.layout.padding
//import androidx.compose.material3.*
//import androidx.compose.runtime.*
//import androidx.compose.ui.Modifier
//import androidx.navigation.NavHostController
//import androidx.navigation.compose.NavHost
//import androidx.navigation.compose.composable
//import androidx.navigation.compose.currentBackStackEntryAsState
//import androidx.navigation.compose.rememberNavController
//import com.nextcloud.apps.bookmarks.ui.AddEditBookmarkScreen
//import com.nextcloud.apps.bookmarks.ui.BookmarksScreen
//import com.nextcloud.apps.deck.ui.DeckBoardsScreen
//import com.nextcloud.apps.home.ui.AppSwitcherBottomBar
//import com.nextcloud.apps.home.ui.AppsGridScreen
//import com.nextcloud.apps.home.model.NextcloudApp
//
//@Composable
//fun NextcloudNavHost(
//    modifier: Modifier = Modifier,
//    navController: NavHostController = rememberNavController()
//) {
//    val navBackStackEntry by navController.currentBackStackEntryAsState()
//    val currentRoute = navBackStackEntry?.destination?.route
//
//    // Determine which app is currently selected based on route
//    val currentApp = when {
//        currentRoute?.startsWith("deck") == true -> NextcloudApp.DECK
//        currentRoute?.startsWith("bookmarks") == true -> NextcloudApp.BOOKMARKS
//        else -> null
//    }
//
//    // Show bottom bar only for main app screens
//    val showBottomBar = currentApp != null && currentRoute in listOf(
//        "deck",
//        "bookmarks",
//        "notes",
//        "tasks"
//    )
//
//    Scaffold(
//        modifier = modifier,
//        bottomBar = {
//            if (showBottomBar && currentApp != null) {
//                AppSwitcherBottomBar(
//                    currentApp = currentApp,
//                    onAppClick = { app ->
//                        navController.navigate(app.route) {
//                            popUpTo("home") { saveState = true }
//                            launchSingleTop = true
//                            restoreState = true
//                        }
//                    }
//                )
//            }
//        }
//    ) { paddingValues ->
//        NavHost(
//            navController = navController,
//            startDestination = "home",
//            modifier = Modifier.padding(paddingValues)
//        ) {
//            // Home - Apps Grid
//            composable("home") {
//                AppsGridScreen(
//                    onAppClick = { app ->
//                        navController.navigate(app.route)
//                    },
//                    onSettingsClick = {
//                        navController.navigate("settings")
//                    },
//                    onProfileClick = {
//                        navController.navigate("profile")
//                    }
//                )
//            }
//
//            // Deck App
//            composable("deck") {
//                DeckBoardsScreen(
//                    onBoardClick = { boardId ->
//                        navController.navigate("deck/board/$boardId")
//                    }
//                )
//            }
//
//            composable("deck/board/{boardId}") { backStackEntry ->
//                val boardId = backStackEntry.arguments?.getString("boardId")?.toLongOrNull() ?: 0L
//                // DeckBoardDetailScreen(boardId = boardId)
//            }
//
//            // Bookmarks App
//            composable("bookmarks") {
//                BookmarksScreen(
//                    onNavigateToAdd = {
//                        navController.navigate("bookmarks/add")
//                    },
//                    onNavigateToEdit = { bookmarkId ->
//                        navController.navigate("bookmarks/edit/$bookmarkId")
//                    }
//                )
//            }
//
//            composable("bookmarks/add") {
//                AddEditBookmarkScreen(
//                    onNavigateBack = {
//                        navController.popBackStack()
//                    }
//                )
//            }
//
//            composable("bookmarks/edit/{bookmarkId}") { backStackEntry ->
//                val bookmarkId = backStackEntry.arguments?.getString("bookmarkId")?.toLongOrNull()
//                AddEditBookmarkScreen(
//                    onNavigateBack = {
//                        navController.popBackStack()
//                    }
//                )
//            }
//
//            // Settings
//            composable("settings") {
//                // SettingsScreen()
//            }
//
//            // Profile
//            composable("profile") {
//                // ProfileScreen()
//            }
//
//            // Coming Soon apps - show placeholder
//            NextcloudApp.entries.filter { it.isComingSoon }.forEach { app ->
//                composable(app.route) {
//                    ComingSoonScreen(
//                        appName = app.displayName,
//                        onBack = {
//                            navController.popBackStack()
//                        }
//                    )
//                }
//            }
//        }
//    }
//}
//
//@OptIn(ExperimentalMaterial3Api::class)
//@Composable
//fun ComingSoonScreen(
//    appName: String,
//    onBack: () -> Unit,
//    modifier: Modifier = Modifier
//) {
//    Scaffold(
//        modifier = modifier,
//        topBar = {
//            TopAppBar(
//                title = { Text(appName) },
//                navigationIcon = {
//                    IconButton(onClick = onBack) {
//                        Icon(
//                            imageVector = androidx.compose.material.icons.Icons.Default.ArrowBack,
//                            contentDescription = "Back"
//                        )
//                    }
//                }
//            )
//        }
//    ) { paddingValues ->
//        Box(
//            modifier = Modifier
//                .fillMaxSize()
//                .padding(paddingValues),
//            contentAlignment = androidx.compose.ui.Alignment.Center
//        ) {
//            Column(
//                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
//                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)
//            ) {
//                Icon(
//                    imageVector = androidx.compose.material.icons.Icons.Default.Construction,
//                    contentDescription = null,
//                    modifier = Modifier.size(64.dp),
//                    tint = MaterialTheme.colorScheme.primary
//                )
//                Text(
//                    text = "$appName is coming soon!",
//                    style = MaterialTheme.typography.headlineSmall
//                )
//                Text(
//                    text = "We're working hard to bring you this feature",
//                    style = MaterialTheme.typography.bodyMedium,
//                    color = MaterialTheme.colorScheme.onSurfaceVariant
//                )
//            }
//        }
//    }
//}

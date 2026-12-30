package com.desarrollodroide.nextcloudapps.navigation

import androidx.compose.ui.res.stringResource
import androidx.navigation.NavOptionsBuilder
import androidx.lifecycle.Lifecycle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.currentBackStackEntryAsState
import com.desarrollodroide.nextcloudapps.R
import com.desarrollodroide.nextcloudapps.feature.cospend.navigation.CospendNavigator
import com.desarrollodroide.nextcloudapps.feature.cospend.navigation.CospendRoutes
import com.desarrollodroide.nextcloudapps.feature.cospend.navigation.cospendNavGraph
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.desarrollodroide.nextcloudapps.feature.deck.navigation.DeckRoutes
import com.desarrollodroide.nextcloudapps.feature.bookmarks.navigation.BookmarksRoutes
import com.desarrollodroide.nextcloudapps.feature.news.navigation.NewsRoutes
import com.desarrollodroide.nextcloudapps.feature.notes.navigation.NotesRoutes
import com.desarrollodroide.nextcloudapps.feature.login.navigation.LoginRoutes
import com.desarrollodroide.nextcloudapps.feature.home.navigation.HomeRoutes
import com.desarrollodroide.nextcloudapps.feature.deck.navigation.DeckNavigator
import com.desarrollodroide.nextcloudapps.feature.login.navigation.LoginNavigator
import com.desarrollodroide.nextcloudapps.feature.login.navigation.loginNavGraph
import com.desarrollodroide.nextcloudapps.feature.home.navigation.HomeNavigator
import com.desarrollodroide.nextcloudapps.feature.home.navigation.homeNavGraph
import com.desarrollodroide.nextcloudapps.feature.deck.navigation.deckNavGraph
import com.desarrollodroide.nextcloudapps.feature.bookmarks.navigation.BookmarksNavigator
import com.desarrollodroide.nextcloudapps.feature.bookmarks.navigation.bookmarksNavGraph
import com.desarrollodroide.nextcloudapps.feature.news.navigation.NewsNavigator
import com.desarrollodroide.nextcloudapps.feature.news.navigation.newsNavGraph
import com.desarrollodroide.nextcloudapps.feature.notes.navigation.NotesNavigator
import com.desarrollodroide.nextcloudapps.feature.notes.navigation.notesNavGraph
import com.desarrollodroide.nextcloudapps.feature.tripbook.navigation.TripbookNavigator
import com.desarrollodroide.nextcloudapps.feature.tripbook.navigation.TripbookRoutes
import com.desarrollodroide.nextcloudapps.feature.tripbook.navigation.tripbookNavGraph
import com.desarrollodroide.nextcloudapps.feature.tasks.navigation.TasksNavigator
import com.desarrollodroide.nextcloudapps.feature.tasks.navigation.TasksRoutes
import com.desarrollodroide.nextcloudapps.feature.tasks.navigation.tasksNavGraph
import com.desarrollodroide.nextcloudapps.feature.settings.navigation.SettingsNavigator
import com.desarrollodroide.nextcloudapps.feature.settings.navigation.SettingsRoutes
import com.desarrollodroide.nextcloudapps.feature.settings.navigation.settingsNavGraph
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import org.koin.compose.koinInject
import com.desarrollodroide.nextcloudapps.review.InAppReviewPrompter

/**
 * Navigate **only once** per tap.
 *
 * Two quick taps on the back arrow of Settings would run two `popBackStack()` calls (the second one arrives
 * before the screen has left): Home would be popped too and the app left **blank**, with no way out but Back
 * (which closes the app). So it only acts if the screen that asks for it is still the top one (RESUMED); the
 * second tap lands on an entry that is already leaving and does nothing. The same goes for opening the same
 * destination twice.
 */
private fun NavHostController.isOnScreen(): Boolean =
    currentBackStackEntry?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true

private fun NavHostController.popOnce() {
    if (isOnScreen()) popBackStack()
}

private fun NavHostController.navigateOnce(route: String, builder: NavOptionsBuilder.() -> Unit = {}) {
    if (isOnScreen()) navigate(route, builder)
}

@Composable
fun NextcloudNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    sessionUseCase: SessionUseCase = koinInject()
) {
    // `rememberSaveable`, so that after recreating the activity the destination is already known in the first
    // frame. Otherwise that frame does not draw the NavHost, and a second configuration change arriving in that
    // gap (dark mode + font size at the same time, foldables, resizing windows) saves the NavController without
    // a graph: the restored back stack is lost and the app goes back to Home.
    var startDestination by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        if (startDestination == null) {
            startDestination = if (sessionUseCase.getCurrentSession() != null) {
                HomeRoutes.GRAPH
            } else {
                LoginRoutes.GRAPH
            }
        }
    }

    // Don't render until we know the start destination
    if (startDestination == null) return

    val loginNavigator = object : LoginNavigator {
        override fun goToHome() {
            navController.navigateOnce(HomeRoutes.GRAPH) {
                popUpTo(LoginRoutes.GRAPH) { inclusive = true }
            }
        }
    }
    
    val homeNavigator = object : HomeNavigator {
        override fun goToDeck() {
            navController.navigateOnce(DeckRoutes.GRAPH)
        }

        override fun goToBookmarks() {
            navController.navigateOnce(BookmarksRoutes.GRAPH)
        }

        override fun goToNews() {
            navController.navigateOnce(NewsRoutes.GRAPH)
        }

        override fun goToNotes() {
            navController.navigateOnce(NotesRoutes.GRAPH)
        }

        override fun goToTripbook() {
            navController.navigateOnce(TripbookRoutes.GRAPH)
        }

        override fun goToTasks() {
            navController.navigateOnce(TasksRoutes.GRAPH)
        }

        override fun goToCospend() {
            navController.navigateOnce(CospendRoutes.GRAPH)
        }

        override fun goToSettings() {
            navController.navigateOnce(SettingsRoutes.SCREEN)
        }
    }

    val settingsNavigator = object : SettingsNavigator {
        override fun goToAppTheme() {
            navController.navigateOnce(SettingsRoutes.APP_THEME)
        }

        override fun goToLogin() {
            navController.navigateOnce(LoginRoutes.GRAPH) {
                popUpTo(0) { inclusive = true }
            }
        }

        override fun goBack() {
            navController.popOnce()
        }
    }
    
    val deckNavigator = object : DeckNavigator {
        override fun navigateToBoardDetails(boardId: Int) {
            navController.navigateOnce(DeckRoutes.boardDetails(boardId))
        }

        override fun navigateUp() {
            navController.popOnce()
        }
    }

    val bookmarksNavigator = object : BookmarksNavigator {
        override fun navigateUp() {
            navController.popOnce()
        }
    }

    val newsNavigator = object : NewsNavigator {
        override fun navigateUp() {
            navController.popOnce()
        }
    }

    val notesNavigator = object : NotesNavigator {
        override fun navigateUp() {
            navController.popOnce()
        }
    }

    val tripbookNavigator = object : TripbookNavigator {
        override fun navigateUp() {
            navController.popOnce()
        }

        override fun openPlace(placeId: String) {
            navController.navigateOnce(TripbookRoutes.place(placeId))
        }

        override fun backToMain() {
            navController.popBackStack(TripbookRoutes.MAIN, inclusive = false)
        }

        override fun openPlaceForm(placeId: String?, fromStopId: String?) {
            navController.navigateOnce(TripbookRoutes.placeForm(placeId, fromStopId))
        }

        override fun openTrip(tripId: String) {
            navController.navigateOnce(TripbookRoutes.trip(tripId))
        }

        override fun openSettings() {
            navController.navigateOnce(TripbookRoutes.SETTINGS)
        }

        override fun graphEntry() = navController.getBackStackEntry(TripbookRoutes.GRAPH)
    }

    val tasksNavigator = object : TasksNavigator {
        override fun navigateUp() {
            navController.popOnce()
        }
    }

    val cospendNavigator = object : CospendNavigator {
        override fun navigateUp() {
            navController.popOnce()
        }

        override fun openProject(projectId: String) {
            navController.navigateOnce(CospendRoutes.project(projectId))
        }

        override fun openBill(projectId: String, billId: Long) {
            navController.navigateOnce(CospendRoutes.bill(projectId, billId))
        }

        override fun openBillForm(projectId: String, billId: Long?, copyOf: Long?) {
            navController.navigateOnce(CospendRoutes.billForm(projectId, billId, copyOf))
        }

        override fun openBin(projectId: String) {
            navController.navigateOnce(CospendRoutes.bin(projectId))
        }

        override fun graphEntry() = navController.getBackStackEntry(CospendRoutes.GRAPH)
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

        settingsNavGraph(
            navigator = settingsNavigator
        )

        deckNavGraph(
            navigator = deckNavigator
        )

        bookmarksNavGraph(
            navigator = bookmarksNavigator
        )

        newsNavGraph(
            navigator = newsNavigator
        )

        notesNavGraph(
            navigator = notesNavigator
        )

        tripbookNavGraph(
            navigator = tripbookNavigator
        )

        tasksNavGraph(
            navigator = tasksNavigator
        )

        cospendNavGraph(
            navigator = cospendNavigator
        )
    }

    SessionEndedDialogHost(navController = navController, sessionUseCase = sessionUseCase)
    InAppReviewHost(navController = navController)
}

/**
 * Asks for the Play review at a calm moment: **when coming back to Home from another screen**,
 * that is, when something has just finished. Never when opening the app or in the middle of an
 * edit. Whether it is due is decided by [InAppReviewPrompter] (one week, five days of use, once
 * per version).
 *
 * The delay lets the transition finish; if the user leaves Home before that, the effect is
 * cancelled and no review is requested.
 */
@Composable
private fun InAppReviewHost(navController: NavHostController) {
    val activity = LocalActivity.current ?: return
    val prompter = remember { InAppReviewPrompter(activity) }
    val entry by navController.currentBackStackEntryAsState()
    val destination = entry?.destination
    val onHome = destination?.route == HomeRoutes.SCREEN
    val onOtherScreen = destination != null && !onHome &&
        destination.hierarchy.none { it.route == LoginRoutes.GRAPH }
    var comesFromOtherScreen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(onHome, onOtherScreen) {
        if (onOtherScreen) {
            comesFromOtherScreen = true
        } else if (onHome && comesFromOtherScreen) {
            comesFromOtherScreen = false
            delay(800)
            prompter.maybeAsk(activity)
        }
    }
}

/**
 * The server no longer accepts the session (app password revoked or expired).
 *
 * No "Retry" will fix it, so the dialog says what is happening and takes the user to login without deleting
 * local data ([SessionUseCase.signInAgain]). "Not now" parks it until the next session: what is on the device
 * can still be read.
 */
@Composable
private fun SessionEndedDialogHost(navController: NavHostController, sessionUseCase: SessionUseCase) {
    val rejected by sessionUseCase.sessionRejected.collectAsState()
    var parked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(rejected) { if (!rejected) parked = false }

    val entry by navController.currentBackStackEntryAsState()
    val onLogin = entry?.destination?.hierarchy?.any { it.route == LoginRoutes.GRAPH } == true
    if (!rejected || parked || onLogin) return

    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { parked = true },
        title = { Text(stringResource(R.string.app_your_session_has_ended)) },
        text = {
            Text(
                stringResource(R.string.app_the_server_no_longer_accepts_this_devices)
            )
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    sessionUseCase.signInAgain()
                    navController.navigate(LoginRoutes.GRAPH) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }) { Text(stringResource(R.string.app_sign_in_again)) }
        },
        dismissButton = {
            TextButton(onClick = { parked = true }) { Text(stringResource(R.string.app_not_now)) }
        }
    )
}

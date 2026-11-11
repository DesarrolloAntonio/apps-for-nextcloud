package com.desarrollodroide.nextcloudapps.navigation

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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
import com.desarrollodroide.nextcloudapps.feature.bookmarks.navigation.BookmarksNavigator
import com.desarrollodroide.nextcloudapps.feature.bookmarks.navigation.bookmarksNavGraph
import com.desarrollodroide.nextcloudapps.feature.news.navigation.NewsNavigator
import com.desarrollodroide.nextcloudapps.feature.news.navigation.newsNavGraph
import com.desarrollodroide.nextcloudapps.feature.notes.navigation.NotesNavigator
import com.desarrollodroide.nextcloudapps.feature.notes.navigation.notesNavGraph
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import org.koin.compose.koinInject
import com.desarrollodroide.nextcloudapps.review.InAppReviewPrompter

/**
 * Navegar **una sola vez** por toque.
 *
 * QA-A1-14 (2026-09-12): dos toques rápidos en el ← de Settings ejecutaban dos `popBackStack()` —el
 * segundo llega antes de que la pantalla se vaya—, así que se sacaba también a Home y la app se
 * quedaba en **blanco**, sin más salida que Back (que cierra la app). El truco de siempre: sólo
 * actúa si la pantalla que lo pide sigue siendo la de arriba (RESUMED); el segundo toque cae en una
 * entrada que ya está saliendo y no hace nada. Vale igual para abrir dos veces el mismo destino.
 */
private fun NavHostController.enPantalla(): Boolean =
    currentBackStackEntry?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true

private fun NavHostController.popUnaVez() {
    if (enPantalla()) popBackStack()
}

private fun NavHostController.navegarUnaVez(ruta: String, builder: NavOptionsBuilder.() -> Unit = {}) {
    if (enPantalla()) navigate(ruta, builder)
}

@Composable
fun NextcloudNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    sessionUseCase: SessionUseCase = koinInject()
) {
    // QA 2026-11-11: con `produceState(null)` el primer fotograma tras recrear la actividad no
    // pintaba el NavHost. Si llegaba un segundo cambio de configuración en ese hueco (modo oscuro
    // + tamaño de letra a la vez, plegables, ventanas que se redimensionan), el NavController se
    // guardaba sin grafo, perdía la pila restaurada y la app volvía a Home. Guardado con
    // `rememberSaveable`, tras una recreación ya se sabe el destino en el primer fotograma.
    var startDestination by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        if (startDestination == null) {
            startDestination = if (sessionUseCase.getCurrentSession() != null) {
                NavigationRoutes.Home.graph
            } else {
                NavigationRoutes.Login.graph
            }
        }
    }

    // Don't render until we know the start destination
    if (startDestination == null) return

    val loginNavigator = object : LoginNavigator {
        override fun goToHome() {
            navController.navegarUnaVez(NavigationRoutes.Home.graph) {
                popUpTo(NavigationRoutes.Login.graph) { inclusive = true }
            }
        }
        
        override fun goBack() {
            navController.popUnaVez()
        }
    }
    
    val homeNavigator = object : HomeNavigator {
        override fun goToDeck() {
            navController.navegarUnaVez(NavigationRoutes.Deck.graph)
        }

        override fun goToBookmarks() {
            navController.navegarUnaVez(NavigationRoutes.Bookmarks.graph)
        }

        override fun goToNews() {
            navController.navegarUnaVez(NavigationRoutes.News.graph)
        }

        override fun goToNotes() {
            navController.navegarUnaVez(NavigationRoutes.Notes.graph)
        }

        override fun goToSettings() {
            navController.navegarUnaVez(NavigationRoutes.Settings.screen)
        }

        override fun goToAppTheme() {
            navController.navegarUnaVez(NavigationRoutes.Settings.appTheme)
        }

        override fun goToLogin() {
            navController.navegarUnaVez(NavigationRoutes.Login.graph) {
                popUpTo(0) { inclusive = true }
            }
        }

        override fun goBack() {
            navController.popUnaVez()
        }
    }
    
    val deckNavigator = object : DeckNavigator {
        override fun navigateToBoardDetails(boardId: Int) {
            navController.navegarUnaVez(NavigationRoutes.Deck.createBoardDetailsRoute(boardId))
        }

        override fun navigateToCardDetails(boardId: Int, cardId: Int) {
            navController.navegarUnaVez(NavigationRoutes.Deck.createCardDetailsRoute(boardId, cardId))
        }

        override fun navigateToUpcomingCards() {
            navController.navegarUnaVez(NavigationRoutes.Deck.upcomingCards)
        }

        override fun navigateUp() {
            navController.navigateUp()
        }
    }

    val bookmarksNavigator = object : BookmarksNavigator {
        override fun navigateToAdd() {
            navController.navegarUnaVez(NavigationRoutes.Bookmarks.add)
        }

        override fun navigateToEdit(bookmarkId: Long) {
            navController.navegarUnaVez(NavigationRoutes.Bookmarks.createEditRoute(bookmarkId))
        }

        override fun navigateUp() {
            navController.navigateUp()
        }
    }

    val newsNavigator = object : NewsNavigator {
        override fun navigateUp() {
            navController.navigateUp()
        }
    }

    val notesNavigator = object : NotesNavigator {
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

        bookmarksNavGraph(
            navigator = bookmarksNavigator
        )

        newsNavGraph(
            navigator = newsNavigator
        )

        notesNavGraph(
            navigator = notesNavigator
        )
    }

    SessionEndedDialogHost(navController = navController, sessionUseCase = sessionUseCase)
    InAppReviewHost(navController = navController)
}

/**
 * Pide la valoración de Play en un momento tranquilo: **al volver a Home desde otra pantalla**, o
 * sea, al acabar algo. Nunca al abrir la app ni a mitad de una edición. Si toca o no lo decide
 * [InAppReviewPrompter] (una semana, cinco días de uso, una vez por versión).
 *
 * La espera deja terminar la transición; si el usuario se va de Home antes, el efecto se cancela
 * y no se pide.
 */
@Composable
private fun InAppReviewHost(navController: NavHostController) {
    val activity = LocalActivity.current ?: return
    val prompter = remember { InAppReviewPrompter(activity) }
    val entrada by navController.currentBackStackEntryAsState()
    val destino = entrada?.destination
    // La pantalla Home exacta y no su grafo: Settings vive dentro del grafo de Home, y el diálogo no
    // debe salir encima de Ajustes.
    val enHome = destino?.route == NavigationRoutes.Home.screen
    val enOtraPantalla = destino != null && !enHome &&
        destino.hierarchy.none { it.route == NavigationRoutes.Login.graph }
    var vieneDeOtraPantalla by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(enHome, enOtraPantalla) {
        if (enOtraPantalla) {
            vieneDeOtraPantalla = true
        } else if (enHome && vieneDeOtraPantalla) {
            vieneDeOtraPantalla = false
            delay(800)
            prompter.maybeAsk(activity)
        }
    }
}

/**
 * QA17-01-11 — el servidor ya no acepta la sesión (app-password revocada o caducada).
 *
 * Antes cada módulo enseñaba «401 Unauthorized» con un «Reintentar» que volvía a fallar, y la única
 * salida —Settings › Logout— no la mencionaba nadie. Ahora se dice qué pasa y se lleva al login sin
 * borrar los datos locales ([SessionUseCase.signInAgain]). «Not now» lo aparca hasta la próxima
 * sesión: se puede seguir leyendo lo que hay en el dispositivo.
 */
@Composable
private fun SessionEndedDialogHost(navController: NavHostController, sessionUseCase: SessionUseCase) {
    val rechazada by sessionUseCase.sessionRejected.collectAsState()
    var aparcado by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(rechazada) { if (!rechazada) aparcado = false }

    val entrada by navController.currentBackStackEntryAsState()
    val enLogin = entrada?.destination?.hierarchy?.any { it.route == NavigationRoutes.Login.graph } == true
    if (!rechazada || aparcado || enLogin) return

    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { aparcado = true },
        title = { Text("Your session has ended") },
        text = {
            Text(
                "The server no longer accepts this device's sign-in: its app password was revoked " +
                    "or has expired. Sign in again to keep syncing. Nothing on this device is deleted."
            )
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    sessionUseCase.signInAgain()
                    navController.navigate(NavigationRoutes.Login.graph) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }) { Text("Sign in again") }
        },
        dismissButton = {
            TextButton(onClick = { aparcado = true }) { Text("Not now") }
        }
    )
}

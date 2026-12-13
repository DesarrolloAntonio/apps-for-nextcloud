package com.desarrollodroide.nextcloudapps.feature.settings.viewmodel

import com.desarrollodroide.nextcloudapps.common.constants.ThemeMode
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.ObservePendingOfflineChangesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Ajustes: apariencia, la cuenta con la que estás (`ABS-01`), el aviso de cambios sin subir antes
 * del logout (COMMON-7 / QA-A1-01) y el propio logout, con su evento de un solo uso.
 *
 * El [SessionUseCase] y el [ObservePendingOfflineChangesUseCase] son los de verdad, montados sobre
 * fakes: así lo que se prueba es lo que la pantalla ve de verdad, no lo que un doble de los casos
 * de uso decida contestar.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private lateinit var settingsRepo: FakeSettingsRepository
    private lateinit var authRepo: FakeAuthRepository
    private lateinit var boardRepo: MinimalFakeBoardRepository
    private lateinit var newsRepo: MinimalFakeNewsRepository
    private lateinit var deckSync: FakeDeckSyncManager
    private lateinit var notesSync: FakeNotesSyncManager
    private lateinit var bookmarksSync: FakeBookmarksSyncManager
    private lateinit var newsSync: FakeNewsSyncManager

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        settingsRepo = FakeSettingsRepository()
        authRepo = FakeAuthRepository().apply { currentSession = testAccount() }
        boardRepo = MinimalFakeBoardRepository()
        newsRepo = MinimalFakeNewsRepository()
        deckSync = FakeDeckSyncManager()
        notesSync = FakeNotesSyncManager()
        bookmarksSync = FakeBookmarksSyncManager()
        newsSync = FakeNewsSyncManager()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() = SettingsViewModel(
        settingsRepository = settingsRepo,
        sessionUseCase = SessionUseCase(authRepo, boardRepo, newsRepo, clearWebViewCookies = {}),
        observePendingOfflineChangesUseCase = ObservePendingOfflineChangesUseCase(
            deckSyncManager = deckSync,
            notesSyncManager = notesSync,
            bookmarksSyncManager = bookmarksSync,
            newsSyncManager = newsSync
        )
    )

    // MARK: - Apariencia

    @Test
    fun `al arrancar publica la apariencia guardada`() = runTest {
        settingsRepo = FakeSettingsRepository(
            initialTheme = ThemeMode.DARK,
            initialDynamicColors = false,
            initialSeedColor = 0xFF336699.toInt(),
            initialBlur = false
        )

        val state = createViewModel().state.value

        assertEquals(ThemeMode.DARK, state.themeMode)
        assertTrue(state.isDarkMode)
        assertFalse(state.useDynamicColors)
        assertEquals(0xFF336699.toInt(), state.seedColor)
        assertFalse(state.useBlurEffects)
    }

    @Test
    fun `isDarkMode sale del modo guardado y en AUTO es false`() = runTest {
        val viewModel = createViewModel()
        assertEquals(ThemeMode.AUTO, viewModel.state.value.themeMode)
        assertFalse(viewModel.state.value.isDarkMode)

        // El repositorio cambia por otro lado (otra pantalla, iOS): el estado lo sigue en vivo.
        settingsRepo.theme.value = ThemeMode.DARK

        assertEquals(ThemeMode.DARK, viewModel.state.value.themeMode)
        assertTrue(viewModel.state.value.isDarkMode)
    }

    @Test
    fun `toggleTheme pasa de AUTO a DARK y de DARK a LIGHT`() = runTest {
        val viewModel = createViewModel()

        viewModel.toggleTheme()
        assertEquals(ThemeMode.DARK, viewModel.state.value.themeMode)

        viewModel.toggleTheme()
        assertEquals(ThemeMode.LIGHT, viewModel.state.value.themeMode)
        assertFalse(viewModel.state.value.isDarkMode)
        assertEquals(listOf(ThemeMode.DARK, ThemeMode.LIGHT), settingsRepo.setThemeModeCalls)
    }

    @Test
    fun `setThemeMode guarda el modo elegido`() = runTest {
        val viewModel = createViewModel()

        viewModel.setThemeMode(ThemeMode.LIGHT)

        assertEquals(listOf(ThemeMode.LIGHT), settingsRepo.setThemeModeCalls)
        assertEquals(ThemeMode.LIGHT, viewModel.state.value.themeMode)
    }

    @Test
    fun `elegir un color semilla apaga los colores dinamicos`() = runTest {
        // Con los dinámicos encendidos, Material You manda sobre la semilla y el color elegido no
        // se vería: elegir uno tiene que apagarlos.
        val viewModel = createViewModel()
        assertTrue(viewModel.state.value.useDynamicColors)

        viewModel.setSeedColor(0xFF336699.toInt())

        assertEquals(listOf(false), settingsRepo.setUseDynamicColorsCalls)
        assertEquals(listOf<Int?>(0xFF336699.toInt()), settingsRepo.setSeedColorCalls)
        assertFalse(viewModel.state.value.useDynamicColors)
        assertEquals(0xFF336699.toInt(), viewModel.state.value.seedColor)
    }

    @Test
    fun `el preset Terracotta guarda null y tambien apaga los colores dinamicos`() = runTest {
        // `null` es «la paleta propia de la app», no «sin elegir»: también tiene que verse.
        settingsRepo = FakeSettingsRepository(initialSeedColor = 0xFF336699.toInt())
        val viewModel = createViewModel()

        viewModel.setSeedColor(null)

        assertEquals(listOf(false), settingsRepo.setUseDynamicColorsCalls)
        assertEquals(listOf<Int?>(null), settingsRepo.setSeedColorCalls)
        assertFalse(viewModel.state.value.useDynamicColors)
        assertNull(viewModel.state.value.seedColor)
    }

    @Test
    fun `encender los colores dinamicos no borra el color semilla`() = runTest {
        // La pareja del anterior: el interruptor sólo toca lo suyo; si se vuelve a apagar, el color
        // que había elegido el usuario sigue ahí.
        settingsRepo = FakeSettingsRepository(initialDynamicColors = false, initialSeedColor = 0xFF336699.toInt())
        val viewModel = createViewModel()

        viewModel.setUseDynamicColors(true)

        assertEquals(listOf(true), settingsRepo.setUseDynamicColorsCalls)
        assertTrue(settingsRepo.setSeedColorCalls.isEmpty())
        assertTrue(viewModel.state.value.useDynamicColors)
        assertEquals(0xFF336699.toInt(), viewModel.state.value.seedColor)
    }

    @Test
    fun `setUseBlurEffects guarda el valor y el estado lo refleja`() = runTest {
        val viewModel = createViewModel()

        viewModel.setUseBlurEffects(false)

        assertEquals(listOf(false), settingsRepo.setUseBlurEffectsCalls)
        assertFalse(viewModel.state.value.useBlurEffects)
    }

    // MARK: - Cuenta (ABS-01)

    @Test
    fun `publica el servidor el usuario y el nombre de la cuenta`() = runTest {
        // ABS-01: la sección *Account* era sólo el botón de cerrar sesión; la app no decía en
        // ningún sitio a qué servidor estabas conectado.
        authRepo.currentSession = testAccount(
            serverUrl = "https://nube.example.org",
            username = "marta",
            displayName = "Marta G."
        )

        val state = createViewModel().state.value

        assertEquals("https://nube.example.org", state.serverUrl)
        assertEquals("marta", state.username)
        assertEquals("Marta G.", state.displayName)
    }

    @Test
    fun `sin nombre visible se ensena el usuario`() = runTest {
        authRepo.currentSession = testAccount(username = "marta", displayName = null)

        val state = createViewModel().state.value

        assertEquals("marta", state.displayName, "un nombre vacío dejaría la fila en blanco")
    }

    @Test
    fun `sin sesion no hay cuenta ni pendientes y no se observa ningun contador`() = runTest {
        authRepo.currentSession = null
        deckSync.pendingCount.value = 3

        val state = createViewModel().state.value

        assertEquals("", state.serverUrl)
        assertEquals("", state.username)
        assertEquals("", state.displayName)
        assertEquals(0, state.pendingOfflineChanges, "sin sesión no hay nada pendiente que perder")
        assertTrue(notesSync.observedAccounts.isEmpty())
        assertTrue(newsSync.observedAccountIds.isEmpty())
    }

    // MARK: - Pendientes de subir (COMMON-7 / QA-A1-01)

    @Test
    fun `los pendientes suman los cuatro modulos`() = runTest {
        // Potencias de dos: cualquier módulo que falte da una suma distinta, y cuál falta se lee
        // en el número.
        authRepo.currentSession = testAccount(id = "cuenta-1")
        deckSync.pendingCount.value = 1
        notesSync.pendingCount.value = 2
        bookmarksSync.pendingCount.value = 4
        newsSync.pendingCount.value = 8

        val viewModel = createViewModel()

        assertEquals(15, viewModel.state.value.pendingOfflineChanges)
        assertEquals("cuenta-1", notesSync.observedAccounts.single().id)
        assertEquals(listOf("cuenta-1"), newsSync.observedAccountIds)
    }

    @Test
    fun `un cambio pendiente solo de News tambien avisa`() = runTest {
        // QA-A1-01 (2026-09-11): «aquí se perdió News una vez». Con un artículo marcado leído sin
        // red, el diálogo del logout no avisaba y la marca se perdía al cerrar sesión.
        newsSync.pendingCount.value = 1

        val viewModel = createViewModel()

        assertEquals(1, viewModel.state.value.pendingOfflineChanges)
    }

    @Test
    fun `el contador de pendientes sigue a los modulos en vivo`() = runTest {
        val viewModel = createViewModel()
        assertEquals(0, viewModel.state.value.pendingOfflineChanges)

        deckSync.pendingCount.value = 3
        assertEquals(3, viewModel.state.value.pendingOfflineChanges)

        deckSync.pendingCount.value = 0
        notesSync.pendingCount.value = 1
        assertEquals(1, viewModel.state.value.pendingOfflineChanges)
    }

    // MARK: - Logout

    @Test
    fun `cerrar sesion borra las bases y la sesion y manda al login`() = runTest {
        val viewModel = createViewModel()
        assertFalse(viewModel.state.value.shouldNavigateToLogin)

        viewModel.logout()

        assertEquals(1, boardRepo.clearLocalCacheCalls)
        assertEquals(1, newsRepo.clearLocalCacheCalls)
        assertEquals(1, authRepo.clearSessionCalls)
        assertTrue(viewModel.state.value.shouldNavigateToLogin)
        assertFalse(viewModel.state.value.isLoading)
    }

    @Test
    fun `mientras se cierra sesion se ve cargando y aun no se navega`() = runTest {
        val gate = CompletableDeferred<Unit>()
        boardRepo.clearLocalCacheGate = gate
        val viewModel = createViewModel()

        viewModel.logout()

        assertTrue(viewModel.state.value.isLoading)
        assertFalse(viewModel.state.value.shouldNavigateToLogin, "no se navega con la limpieza a medias")
        assertEquals(0, authRepo.clearSessionCalls)

        gate.complete(Unit)

        assertFalse(viewModel.state.value.isLoading)
        assertTrue(viewModel.state.value.shouldNavigateToLogin)
        assertEquals(1, authRepo.clearSessionCalls)
    }

    @Test
    fun `si un paso de la limpieza falla se cierra sesion igual y se navega al login`() = runTest {
        // COMMON-7: cada paso del logout va aislado. Antes, un fallo en el primero abortaba los
        // demás y dejaba media cuenta anterior en el disco.
        //
        // Nota: el `catch` de `SettingsViewModel.logout` no se puede alcanzar con el
        // `SessionUseCase` de verdad, porque éste se traga la excepción de cada paso. Lo que pasa de
        // verdad cuando algo falla es esto.
        boardRepo.clearLocalCacheThrows = true
        val viewModel = createViewModel()

        viewModel.logout()

        assertEquals(1, boardRepo.clearLocalCacheCalls)
        assertEquals(1, newsRepo.clearLocalCacheCalls, "los pasos de después se ejecutan igual")
        assertEquals(1, authRepo.clearSessionCalls, "y la sesión se tira")
        assertTrue(viewModel.state.value.shouldNavigateToLogin)
        assertFalse(viewModel.state.value.isLoading)
    }

    @Test
    fun `onNavigatedToLogin baja el evento y una emision posterior no lo vuelve a subir`() = runTest {
        // En iOS este ViewModel vive todo el proceso: tras cerrar sesión y volver a entrar, crear
        // una tarjeta (cambia `pendingOfflineChanges`) mandaba otra vez al login.
        val viewModel = createViewModel()
        viewModel.logout()
        assertTrue(viewModel.state.value.shouldNavigateToLogin)

        viewModel.onNavigatedToLogin()
        assertFalse(viewModel.state.value.shouldNavigateToLogin)

        deckSync.pendingCount.value = 5

        // La emisión llega (la pareja: el estado sí ha cambiado)…
        assertEquals(5, viewModel.state.value.pendingOfflineChanges)
        // …y no trae otra vez el evento.
        assertFalse(viewModel.state.value.shouldNavigateToLogin)
    }
}

package com.desarrollodroide.nextcloudapps.feature.settings.viewmodel

import com.desarrollodroide.nextcloudapps.model.ThemeMode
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
 * Settings: appearance, the account you are signed in with, the warning about unsynced changes
 * before logout, and the logout itself, with its one-shot event.
 *
 * [SessionUseCase] and [ObservePendingOfflineChangesUseCase] are the real ones, built on fakes: so
 * what is tested is what the screen really sees, not what a use-case double decides to answer.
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
    fun `on start it publishes the stored appearance`() = runTest {
        settingsRepo = FakeSettingsRepository(
            initialTheme = ThemeMode.DARK,
            initialDynamicColors = false,
            initialSeedColor = 0xFF336699.toInt(),
            initialBlur = false
        )

        val state = createViewModel().state.value

        assertEquals(ThemeMode.DARK, state.themeMode)
        assertFalse(state.useDynamicColors)
        assertEquals(0xFF336699.toInt(), state.seedColor)
        assertFalse(state.useBlurEffects)
    }

    @Test
    fun `the theme follows the stored one when it changes elsewhere`() = runTest {
        val viewModel = createViewModel()
        assertEquals(ThemeMode.AUTO, viewModel.state.value.themeMode)

        // The repository changes from elsewhere (another screen, iOS): the state follows it live.
        settingsRepo.theme.value = ThemeMode.DARK

        assertEquals(ThemeMode.DARK, viewModel.state.value.themeMode)
    }

    @Test
    fun `setThemeMode stores the chosen mode`() = runTest {
        val viewModel = createViewModel()

        viewModel.setThemeMode(ThemeMode.LIGHT)

        assertEquals(listOf(ThemeMode.LIGHT), settingsRepo.setThemeModeCalls)
        assertEquals(ThemeMode.LIGHT, viewModel.state.value.themeMode)
    }

    @Test
    fun `choosing a seed color turns off dynamic colors`() = runTest {
        // With dynamic colors on, Material You wins over the seed and the chosen color would not
        // show: choosing one has to turn them off.
        val viewModel = createViewModel()
        assertTrue(viewModel.state.value.useDynamicColors)

        viewModel.setSeedColor(0xFF336699.toInt())

        assertEquals(listOf(false), settingsRepo.setUseDynamicColorsCalls)
        assertEquals(listOf<Int?>(0xFF336699.toInt()), settingsRepo.setSeedColorCalls)
        assertFalse(viewModel.state.value.useDynamicColors)
        assertEquals(0xFF336699.toInt(), viewModel.state.value.seedColor)
    }

    @Test
    fun `the Terracotta preset stores null and also turns off dynamic colors`() = runTest {
        // `null` is "the app's own palette", not "none chosen": it must show too.
        settingsRepo = FakeSettingsRepository(initialSeedColor = 0xFF336699.toInt())
        val viewModel = createViewModel()

        viewModel.setSeedColor(null)

        assertEquals(listOf(false), settingsRepo.setUseDynamicColorsCalls)
        assertEquals(listOf<Int?>(null), settingsRepo.setSeedColorCalls)
        assertFalse(viewModel.state.value.useDynamicColors)
        assertNull(viewModel.state.value.seedColor)
    }

    @Test
    fun `turning on dynamic colors does not erase the seed color`() = runTest {
        // The counterpart of the previous one: the switch only touches its own setting; if it is
        // turned off again, the color the user had chosen is still there.
        settingsRepo = FakeSettingsRepository(initialDynamicColors = false, initialSeedColor = 0xFF336699.toInt())
        val viewModel = createViewModel()

        viewModel.setUseDynamicColors(true)

        assertEquals(listOf(true), settingsRepo.setUseDynamicColorsCalls)
        assertTrue(settingsRepo.setSeedColorCalls.isEmpty())
        assertTrue(viewModel.state.value.useDynamicColors)
        assertEquals(0xFF336699.toInt(), viewModel.state.value.seedColor)
    }

    @Test
    fun `setUseBlurEffects stores the value and the state reflects it`() = runTest {
        val viewModel = createViewModel()

        viewModel.setUseBlurEffects(false)

        assertEquals(listOf(false), settingsRepo.setUseBlurEffectsCalls)
        assertFalse(viewModel.state.value.useBlurEffects)
    }

    // MARK: - Account

    @Test
    fun `publishes the server the user and the account name`() = runTest {
        authRepo.currentSession = testAccount(
            serverUrl = "https://cloud.example.org",
            username = "marta",
            displayName = "Marta G."
        )

        val state = createViewModel().state.value

        assertEquals("https://cloud.example.org", state.serverUrl)
        assertEquals("marta", state.username)
        assertEquals("Marta G.", state.displayName)
    }

    @Test
    fun `without a display name the username is shown`() = runTest {
        authRepo.currentSession = testAccount(username = "marta", displayName = null)

        val state = createViewModel().state.value

        assertEquals("marta", state.displayName, "an empty name would leave the row blank")
    }

    @Test
    fun `without a session there is no account or pending changes and no counter is observed`() = runTest {
        authRepo.currentSession = null
        deckSync.pendingCount.value = 3

        val state = createViewModel().state.value

        assertEquals("", state.serverUrl)
        assertEquals("", state.username)
        assertEquals("", state.displayName)
        assertEquals(0, state.pendingOfflineChanges, "without a session there is nothing pending to lose")
        assertTrue(notesSync.observedAccounts.isEmpty())
        assertTrue(newsSync.observedAccountIds.isEmpty())
    }

    // MARK: - Pending uploads

    @Test
    fun `pending changes add up over the four modules`() = runTest {
        // Powers of two: any missing module gives a different sum, and which one is missing can be
        // read from the number.
        authRepo.currentSession = testAccount(id = "account-1")
        deckSync.pendingCount.value = 1
        notesSync.pendingCount.value = 2
        bookmarksSync.pendingCount.value = 4
        newsSync.pendingCount.value = 8

        val viewModel = createViewModel()

        assertEquals(15, viewModel.state.value.pendingOfflineChanges)
        assertEquals("account-1", notesSync.observedAccounts.single().id)
        assertEquals(listOf("account-1"), newsSync.observedAccountIds)
    }

    @Test
    fun `a pending change only in News also warns`() = runTest {
        // With an article marked as read offline, the logout dialog must warn: otherwise the mark
        // is lost on sign-out.
        newsSync.pendingCount.value = 1

        val viewModel = createViewModel()

        assertEquals(1, viewModel.state.value.pendingOfflineChanges)
    }

    @Test
    fun `the pending counter follows the modules live`() = runTest {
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
    fun `logging out deletes the databases and the session and goes to login`() = runTest {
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
    fun `while logging out it shows loading and does not navigate yet`() = runTest {
        val gate = CompletableDeferred<Unit>()
        boardRepo.clearLocalCacheGate = gate
        val viewModel = createViewModel()

        viewModel.logout()

        assertTrue(viewModel.state.value.isLoading)
        assertFalse(viewModel.state.value.shouldNavigateToLogin, "no navigation while the cleanup is half done")
        assertEquals(0, authRepo.clearSessionCalls)

        gate.complete(Unit)

        assertFalse(viewModel.state.value.isLoading)
        assertTrue(viewModel.state.value.shouldNavigateToLogin)
        assertEquals(1, authRepo.clearSessionCalls)
    }

    @Test
    fun `if a cleanup step fails the logout still completes and goes to login`() = runTest {
        // Each logout step is isolated. Otherwise a failure in the first one would abort the rest
        // and leave half of the previous account on disk.
        //
        // Note: the `catch` in `SettingsViewModel.logout` cannot be reached with the real
        // `SessionUseCase`, because it swallows the exception of each step. What really happens
        // when something fails is this.
        boardRepo.clearLocalCacheThrows = true
        val viewModel = createViewModel()

        viewModel.logout()

        assertEquals(1, boardRepo.clearLocalCacheCalls)
        assertEquals(1, newsRepo.clearLocalCacheCalls, "the later steps run anyway")
        assertEquals(1, authRepo.clearSessionCalls, "and the session is dropped")
        assertTrue(viewModel.state.value.shouldNavigateToLogin)
        assertFalse(viewModel.state.value.isLoading)
    }

    @Test
    fun `onNavigatedToLogin lowers the event and a later emission does not raise it again`() = runTest {
        // On iOS this ViewModel lives for the whole process: after logging out and back in, creating
        // a card (which changes `pendingOfflineChanges`) would send the user to login again.
        val viewModel = createViewModel()
        viewModel.logout()
        assertTrue(viewModel.state.value.shouldNavigateToLogin)

        viewModel.onNavigatedToLogin()
        assertFalse(viewModel.state.value.shouldNavigateToLogin)

        authRepo.currentSession = testAccount()
        deckSync.pendingCount.value = 5

        // The emission arrives (the counterpart: the state did change)…
        assertEquals(5, viewModel.state.value.pendingOfflineChanges)
        // …and does not carry the event again.
        assertFalse(viewModel.state.value.shouldNavigateToLogin)
    }

    @Test
    fun `another account replaces the previous one in the screen`() = runTest {
        // On iOS it is created before signing in, and it sees the accounts that come and go.
        authRepo.currentSession = null
        val viewModel = createViewModel()
        assertEquals("", viewModel.state.value.username)

        authRepo.currentSession = testAccount(id = "a", username = "alice", displayName = null)
        deckSync.pendingCount.value = 2
        assertEquals("alice", viewModel.state.value.username)
        assertEquals(2, viewModel.state.value.pendingOfflineChanges)

        authRepo.currentSession = null
        authRepo.currentSession = testAccount(id = "b", username = "bob", displayName = null)
        assertEquals("bob", viewModel.state.value.username)
    }
}

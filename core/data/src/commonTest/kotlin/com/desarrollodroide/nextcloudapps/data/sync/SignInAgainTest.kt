package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckDatabase
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckServer
import com.desarrollodroide.nextcloudapps.data.repository.deck.StubActivityApi
import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.news.FakeNewsRoom
import com.desarrollodroide.nextcloudapps.data.repository.news.FakeNewsServer
import com.desarrollodroide.nextcloudapps.data.repository.news.NewsRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.notes.FakeNoteDao
import com.desarrollodroide.nextcloudapps.data.repository.notes.NotesRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.security.SecureSettings
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.UnsentChangesException
import com.desarrollodroide.nextcloudapps.model.LoginFlowResponse
import com.desarrollodroide.nextcloudapps.model.PollResponse
import com.desarrollodroide.nextcloudapps.model.ServerValidationResult
import com.desarrollodroide.nextcloudapps.model.notes.NoteDraft
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.AppPasswordResult
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.NextcloudAuthApi
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.UserInfo
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * The server ends the session with a note waiting to be uploaded, and somebody signs in again.
 *
 * Everything is the real thing except the server and the tables: signing in, the session and Notes.
 */
class SignInAgainTest {

    private val dao = FakeNoteDao()
    private val notes = NotesRepositoryImpl(FakeNotesServer(), dao)

    /** What was asked when signing in again, and how many changes of `antonio` are still on the device afterwards. */
    private data class Ending(val isAsked: Boolean, val stillWaiting: Int)

    private suspend fun TestScope.signInAgainAs(
        name: String,
        address: String = LAN,
        isLosingThem: Boolean = false
    ): Ending {
        val accounts = AuthRepositoryImpl(
            TheSamePerson, SettingsInMemory(), NextcloudNetworkSession(), StandardTestDispatcher(testScheduler)
        )
        val room = FakeNewsRoom()
        val session = SessionUseCase(
            authRepository = accounts,
            boardRepository =
                BoardRepositoryImpl(FakeDeckServer(), StubActivityApi(), FakeDeckDatabase(), MapSettings()) { 0 },
            newsRepository = NewsRepositoryImpl(
                FakeNewsServer(), room.itemDao, room.feedDao, room.folderDao, NewsSyncMemory(MapSettings())
            ),
            notesRepository = notes,
            pendingChangesOf = { NotesSyncManager(FakeNotesServer(), dao).observePendingSyncCount(it).first() },
            clearWebViewCookies = {}
        )
        suspend fun signIn(name: String, address: String, isLosingThem: Boolean = false): Result<Unit> {
            // As the browser does it: the server gives back the name that was typed.
            val account = accounts
                .createAccountFromPollResponse(PollResponse(address, name, "app password"), address, ownsAppPassword = true)
            return session.startSession(account, isLosingThem)
        }

        signIn("antonio", LAN).getOrThrow()
        val me = assertNotNull(session.getCurrentSession())
        notes.saveDraft(me, noteId = null, NoteDraft("Shopping", "Milk", ""), opened = null).getOrThrow()
        assertEquals(1, dao.getPendingNotes("antonio@$LAN").size, "the note was waiting to be uploaded")

        session.signInAgain()
        val again = signIn(name, address)
        val isAsked = again.exceptionOrNull() is UnsentChangesException
        if (isAsked && isLosingThem) signIn(name, address, isLosingThem = true).getOrThrow()

        return Ending(isAsked, dao.getPendingNotes("antonio@$LAN").size)
    }

    @Test
    fun `with the same name nothing is asked and what was waiting is kept`() = runTest {
        assertEquals(Ending(isAsked = false, stillWaiting = 1), signInAgainAs("antonio"))
    }

    @Test
    fun `with another person nothing is deleted until the user says so`() = runTest {
        assertEquals(Ending(isAsked = true, stillWaiting = 1), signInAgainAs("maria"))
    }

    @Test
    fun `and then it is deleted`() = runTest {
        assertEquals(Ending(isAsked = true, stillWaiting = 0), signInAgainAs("maria", isLosingThem = true))
    }

    // ── The same person written in another way ──

    @Test
    fun `with a capital letter nothing is deleted without asking`() = runTest {
        assertEquals(Ending(isAsked = true, stillWaiting = 1), signInAgainAs("Antonio"))
    }

    @Test
    fun `nor with the email`() = runTest {
        assertEquals(Ending(isAsked = true, stillWaiting = 1), signInAgainAs("antonio@example.com"))
    }

    @Test
    fun `nor with the other address of the server`() = runTest {
        assertEquals(Ending(isAsked = true, stillWaiting = 1), signInAgainAs("antonio", VPN))
    }

    private companion object {
        const val LAN = "http://192.168.1.10:8085"
        const val VPN = "http://nas.vpn.example:8086"
    }
}

/** Whatever is typed to sign in, the server says that the user is `antonio`. */
private object TheSamePerson : NextcloudAuthApi {
    override suspend fun getUserInfo(serverUrl: String, username: String, appPassword: String) =
        UserInfo(id = if (username == "maria") "maria" else "antonio")

    override suspend fun startLoginFlow(serverUrl: String): LoginFlowResponse = notUsed()
    override suspend fun pollLoginFlow(pollEndpoint: String, token: String): PollResponse? = notUsed()
    override suspend fun getAppPassword(serverUrl: String, username: String, password: String): AppPasswordResult =
        notUsed()
    override suspend fun getAppPasswordFromOneTime(
        serverUrl: String, username: String, oneTimePassword: String
    ): AppPasswordResult = notUsed()
    override suspend fun verifyServer(serverUrl: String): Boolean = notUsed()
    override suspend fun validateServer(serverUrl: String): ServerValidationResult = notUsed()
    override suspend fun probeLoginEndpoint(pollEndpointUrl: String): ServerValidationResult = notUsed()
    override suspend fun deleteAppPassword(serverUrl: String, username: String, appPassword: String) = true

    private fun notUsed(): Nothing = throw AssertionError("should not be called in this test")
}

internal class SettingsInMemory : SecureSettings {
    private val values = mutableMapOf<String, String>()
    override fun putString(key: String, value: String) { values[key] = value }
    override fun getString(key: String): String? = values[key]
    override fun remove(key: String) { values.remove(key) }
}

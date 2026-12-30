package com.desarrollodroide.nextcloudapps.e2e.login

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.notes.NotesRepository
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.ObservePendingOfflineChangesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.UnsentChangesException
import com.desarrollodroide.nextcloudapps.e2e.deck.E2ETestConfig
import com.desarrollodroide.nextcloudapps.e2e.deck.NetworkHelper
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.NoteDraft
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext

/**
 * Who sees what is left on the device when a session ends and somebody signs in, with the real databases and the real
 * secure store. Always offline: nothing of this reaches the server.
 */
@RunWith(AndroidJUnit4::class)
class AccountSwitchE2ETest {

    private val koin get() = GlobalContext.get()
    private val session get() = koin.get<SessionUseCase>()
    private val boards get() = koin.get<BoardRepository>()
    private val notes get() = koin.get<NotesRepository>()

    private val accountA = E2ETestConfig.accountA.toSession()
    private val accountB = E2ETestConfig.accountB.toSession()

    private fun E2ETestConfig.Account.toSession() = NextcloudAccount(
        id = accountId(E2ETestConfig.serverUrl),
        serverUrl = E2ETestConfig.serverUrl,
        username = username,
        displayName = username,
        appPassword = appPassword
    )

    private suspend fun pendingOf(account: NextcloudAccount) =
        koin.get<ObservePendingOfflineChangesUseCase>()(account).first()

    @Before
    fun startWithChangesOfAWaiting() = runBlocking {
        NetworkHelper.goOffline()
        session.logout()
        session.startSession(accountA).getOrThrow()
        boards.createBoard(accountA, title = "QA_SWITCH", color = "0082c9").getOrThrow()
        notes.saveDraft(accountA, noteId = null, draft = NoteDraft("QA_SWITCH", "mine", ""), opened = null).getOrThrow()
        assertEquals(2, pendingOf(accountA))
        session.signInAgain()
    }

    @After
    fun leaveNothing() {
        runBlocking {
            session.logout()
            session.startSession(accountA)
        }
        NetworkHelper.goOnline()
    }

    @Test
    fun theSameAccountFindsWhatItHadNotUploaded() = runBlocking {
        session.startSession(accountA).getOrThrow()

        assertEquals(2, pendingOf(accountA))
        assertEquals(listOf("QA_SWITCH"), boards.observeBoards(accountA).first().map { it.title })
    }

    @Test
    fun anotherAccountFindsNothing() = runBlocking {
        val asked = session.startSession(accountB).exceptionOrNull() as? UnsentChangesException
        assertEquals("nothing is deleted without asking", 2, asked?.count)
        assertEquals(2, pendingOf(accountA))

        session.startSession(accountB, discardUnsentChanges = true).getOrThrow()

        assertEquals("the changes of A would go up to the account of B", 0, pendingOf(accountB))
        assertTrue(boards.observeBoards(accountB).first().isEmpty())
        assertTrue(notes.observeNotes(accountA).first().isEmpty())
    }
}

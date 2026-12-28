package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.BookmarksRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.FakeBookmarkDao
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.FakeBookmarkFolderDao
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.FakeBookmarkTagDao
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.FakeBookmarksApi
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.folderEntity
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckServer
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.notes.FakeNoteDao
import com.desarrollodroide.nextcloudapps.data.repository.notes.NotesRepositoryImpl
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageFoldersUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ObserveBoardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.GetNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.share.ExportShareDestinationsUseCase
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.PollResponse
import com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** For the server they are `ana`, whatever they sign in with. It is the user of [FakeDeckServer]. */
class SignedInWithEmailTest {

    private val server = FakeDeckServer()
    private val phone = DeckPhone(
        server,
        NextcloudAccount(
            id = "1", serverUrl = "https://c", username = "ana@example.com", appPassword = "p", userId = "ana"
        )
    )

    // The app remembers in memory which id each thing was given, and other tests use the first ones.
    init { repeat(FIRST_ID) { server.nextId() } }

    private val board = FakeDeckServer.SBoard(server.nextId(), "Home", "0082c9")
    private val todo = FakeDeckServer.SStack(server.nextId(), board.id, "To do", 0)
    private val milk = FakeDeckServer.SCard(server.nextId(), todo.id, "Milk", "")

    @BeforeTest
    fun `the device has what the server has`() = runTest {
        server.boards[board.id] = board
        server.stacks[todo.id] = todo
        server.cards[milk.id] = milk
        phone.sync(board.id)
    }

    @Test
    fun `a comment whose answer is lost is not written twice`() = runTest {
        server.afterwards = { server.afterwards = {}; throw RuntimeException("lost") }
        phone.app.comments.createComment(phone.account, milk.id, "Bought").getOrThrow()

        val open = phone.app.comments.getComments(phone.account, milk.id).getOrThrow()
        assertEquals(listOf("Bought"), open.map { it.message })
        phone.sync(board.id)

        assertEquals(listOf("Bought"), server.comments.values.map { it.message })
        val here = phone.here.comments.values.single()
        assertEquals("ana" to SyncStatus.SYNCED, here.actorId to here.syncStatus)
    }

    @Test
    fun `a card written offline is already theirs`() = runTest {
        server.before = { throw RuntimeException("offline") }

        val bread = phone.app.cards
            .createCard(phone.account, board.id, todo.id, CreateCardRequest(title = "Bread")).getOrThrow()
        val copy = phone.app.cards.cloneCard(phone.account, board.id, todo.id, milk.id).getOrThrow()

        assertEquals(listOf("ana", "ana"), listOf(bread.owner, copy.owner))
    }

    @Test
    fun `their folders are offered when something is shared from another app`() = runTest {
        val auth = AuthRepositoryImpl(
            TheSamePerson, SettingsInMemory(), NextcloudNetworkSession(), StandardTestDispatcher(testScheduler)
        )
        val answer = PollResponse("https://c", "antonio@example.com", "p")
        auth.saveSession(auth.createAccountFromPollResponse(answer, "https://c", ownsAppPassword = true)).getOrThrow()
        val folders = FakeBookmarkFolderDao()
        folders.stored += listOf("antonio", "maria").mapIndexed { index, owner ->
            folderEntity(index + 1, "antonio@example.com@https://c").copy(userId = owner)
        }
        val bookmarks = BookmarksRepositoryImpl(
            FakeBookmarksApi(), FakeBookmarkDao(), folders, FakeBookmarkTagDao(), MapSettings(), SignOutGuard()
        )
        val destinations = ExportShareDestinationsUseCase(
            auth,
            ObserveBoardsUseCase(auth, phone.app.boards, phone.app.stacks),
            GetNotesUseCase(NotesRepositoryImpl(FakeNotesServer(), FakeNoteDao(), SignOutGuard())),
            ManageFoldersUseCase(bookmarks)
        )

        assertEquals(listOf(1), destinations()?.folders?.map { it.id })
    }

    private companion object {
        const val FIRST_ID = 900_000
    }
}

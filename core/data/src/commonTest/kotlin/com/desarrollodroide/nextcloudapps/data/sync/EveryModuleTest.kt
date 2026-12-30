package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.database.converters.TaskSyncStatus
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkTagEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.NoteEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.PendingCloneOpEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookDownloadEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookOfflinePhotoEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookPhotoUploadEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookRouteEntity
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckServer
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookType
import com.desarrollodroide.nextcloudapps.data.tripbook.string
import com.desarrollodroide.nextcloudapps.data.tripbook.uuidV7
import com.desarrollodroide.nextcloudapps.domain.sync.BookmarksSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.NotesSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.OfflineModule
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.ObservePendingOfflineChangesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SyncAllPendingChangesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.UnsentChangesException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.PollResponse
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBillDraft
import com.desarrollodroide.nextcloudapps.model.cospend.CospendMember
import com.desarrollodroide.nextcloudapps.model.cospend.toDraft
import com.desarrollodroide.nextcloudapps.model.notes.NoteDraft
import com.desarrollodroide.nextcloudapps.model.notes.NotesSyncStatus
import com.desarrollodroide.nextcloudapps.model.tasks.NewTask
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillFields
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** What goes through all the modules at once, with their real code and put together as in the app. */
class EveryModuleTest {

    private val modules = RealModules()
    private val session = modules.koin.get<SessionUseCase>()
    private lateinit var ana: NextcloudAccount

    private suspend fun account(name: String) = modules.accounts
        .createAccountFromPollResponse(PollResponse("https://c", name, "p"), "https://c", ownsAppPassword = true)

    private val board = FakeDeckServer.SBoard(modules.deckServer.nextId(), "Home", "0082c9")
    private val todo = FakeDeckServer.SStack(modules.deckServer.nextId(), board.id, "To do", 0)
    private val milk = FakeDeckServer.SCard(modules.deckServer.nextId(), todo.id, "Milk", "")

    /** Signs in and downloads something of each module that has it on the server. */
    private suspend fun download() = with(modules) {
        ana = account("ana")
        session.startSession(ana).getOrThrow()

        deckServer.listsHaveEtag = true
        deckServer.boards[board.id] = board
        deckServer.stacks[todo.id] = todo
        deckServer.cards[milk.id] = milk
        ManageBoardUseCase(boards, deckQueue).syncBoards(ana).getOrThrow()
        stacks.getStacks(ana, board.id).getOrThrow()

        val folder = newsServer.addFolder("Blogs")
        newsServer.addArticle(newsServer.addFeed("https://example.org/feed", folder))
        news.performInitialSync(ana).getOrThrow()

        tripbookServer.add(TripbookType.PLACE, uuidV7(), "name" to JsonPrimitive("Hallstatt"))
        tripbookQueue.sync(ana).getOrThrow()

        tasksServer.addList("home")
        tasksServer.put("home", "Clean")
        tasksQueue.sync(ana).getOrThrow()

        cospendServer.addProject("trip", CospendMember(1, "Ana"))
        cospendServer.add("trip", CospendBillFields("Dinner", amount = 30.0, payer = 1, payedFor = "1", timestamp = 9))
        cospendServer.clock += 100
        cospendQueue.sync(ana).getOrThrow()
    }

    /**
     * One change in each module, two in Bookmarks, a place without a name, which the server will not take, and three things
     * that wait for the user to choose a version: a note, a task and the amount of an expense.
     */
    private suspend fun changeOffline() = with(modules) {
        val dinner = cospend.observeBills(ana, "trip").first().single().toDraft()
        cospend.changeBill(ana, dinner.copy(amount = 50.0), dinner)
        val project = cospendServer.projects.getValue("trip")
        cospendServer.change("trip", project.bills.keys.single()) { it.copy(amount = 40.0) }
        cospendServer.clock += 100
        cospendQueue.sync(ana).getOrThrow()

        deckServer.before = { throw RuntimeException("offline") }
        newsServer.before = { throw RuntimeException("offline") }
        bookmarksServer.isOffline = true

        boards.createBoard(ana, "Trip", "ff0000").getOrThrow()
        news.markItemRead(ana, newsRoom.items.value.keys.single()).getOrThrow()
        bookmarks.createBookmark(ana, "https://example.org", "Example", "", folders = listOf(-1)).getOrThrow()
        bookmarks.createFolder(ana, "Later").getOrThrow()
        notes.saveDraft(ana, noteId = null, NoteDraft("Shopping", "Milk", ""), opened = null).getOrThrow()
        tripbook.savePlace(ana, PlaceDraft(name = "Bled"))
        tripbook.savePlace(ana, PlaceDraft(name = ""))
        cospend.addBill(ana, "trip", CospendBillDraft(what = "Taxi", amount = 9.0, payerId = 1, owerIds = listOf(1)))
        noteDao.upsertNote(
            NoteEntity(
                id = 7, title = "Ideas", content = "Mine", conflictRemoteContent = "Theirs", accountId = "ana@https://c",
                syncStatus = NotesSyncStatus.CONFLICT
            )
        )
        val list = tasksDao.lists.value.single().id
        tasks.addTask(ana, NewTask(list, "Water the plants")).getOrThrow()
        tasksDao.insertTask(
            TaskEntity(
                accountId = "ana@https://c", listId = list, path = null, title = "Paint",
                syncStatus = TaskSyncStatus.CONFLICT
            )
        )

        deckServer.before = {}
        newsServer.before = {}
        bookmarksServer.isOffline = false
    }

    private suspend fun waiting(): Map<String, Int> =
        modules.koin.getAll<OfflineModule>().associate { it.name to it.observePendingCount(ana).first() }

    @Test
    fun `each module counts what is waiting in it`() = runTest {
        download()
        val everyOne = listOf("bookmarks", "cospend", "deck", "news", "notes", "tasks", "tripbook")
        assertEquals(everyOne, waiting().keys.sorted())
        assertEquals(setOf(0), waiting().values.toSet())

        changeOffline()

        assertEquals(
            mapOf(
                "bookmarks" to 2, "cospend" to 1, "deck" to 1, "news" to 1, "notes" to 1, "tasks" to 1, "tripbook" to 2
            ),
            waiting()
        )
        val pending = modules.koin.get<ObservePendingOfflineChangesUseCase>()
        assertEquals(9, pending(ana).first())
        assertEquals(8, pending(ana, includeReading = false).first(), "reading does not start an upload")
        assertEquals(12, pending.onlyHere(ana).first(), "what has two versions would be lost too")
    }

    @Test
    fun `the background upload empties every queue`() = runTest {
        download()
        changeOffline()

        val outcome = modules.koin.get<SyncAllPendingChangesUseCase>()()

        assertEquals(emptyList(), outcome.failedModules)
        assertTrue(outcome.allSucceeded, "what waits for the user is not for trying again")
        assertEquals(setOf(0), waiting().values.toSet())
        assertTrue(modules.deckServer.boards.values.any { it.title == "Trip" })
        assertTrue(modules.newsServer.articles.values.none { it.unread })
        assertEquals(listOf("Example"), modules.bookmarksServer.marks.values.map { it.title })
        assertTrue(modules.tripbookServer.rows.values.any { it.fields.string("name") == "Bled" })
        assertTrue(modules.tasksServer.files("home").values.any { "SUMMARY:Water the plants" in it })
        val onlyHere = modules.koin.get<ObservePendingOfflineChangesUseCase>().onlyHere(ana).first()
        assertEquals(listOf("Taxi"), modules.cospendServer.billsOf("trip").map { it.what } - "Dinner")
        assertEquals(4, onlyHere, "the note, the task and the expense with two versions, and the place without a name")
    }

    /** Something in the tables that [changeOffline] leaves empty. */
    private suspend fun fillTheRest() = with(modules) {
        bookmarkTagDao.upsertTags(listOf(BookmarkTagEntity("kotlin", accountId = "ana@https://c")))
        bookmarksSettings.putString("bookmarks_root_hash_1", "abc")
        newsMemory.starsToCheck = setOf(1)
        deckDatabase.pendingCloneOpDao().insert(PendingCloneOpEntity(-9, milk.id, board.id, todo.id))
        val owner = "ana@https://c"
        tripbookDao.putUpload(TripbookPhotoUploadEntity(owner, "photo", "uploads/photo.jpg", "image/jpeg", 0))
        tripbookDao.putRoute(TripbookRouteEntity(owner, "trip", "{}"))
        tripbookDao.putDownload(TripbookDownloadEntity(owner, "trip", isComplete = true, mapBytes = 0, mapSignature = null))
        tripbookDao.putOfflinePhoto(TripbookOfflinePhotoEntity(owner, "other", "trip", "trips/trip/other", 1))
    }

    @Test
    fun `another account asks first and then nothing of any module stays on the device`() = runTest {
        // Whoever signs in next would see it, and what had not been uploaded would go up to their server.
        download()
        changeOffline()
        fillTheRest()
        val before = modules.kept()
        assertEquals(emptyMap(), before.filterValues { it == 0 }, "without anything to delete it would prove nothing")

        val asked = session.startSession(account("maria")).exceptionOrNull()

        assertIs<UnsentChangesException>(asked)
        assertEquals("ana", asked.owner.username)
        assertEquals(before, modules.kept(), "nothing is deleted yet")

        session.startSession(account("maria"), discardUnsentChanges = true).getOrThrow()

        assertEquals(emptyMap(), modules.kept().filterValues { it != 0 })
    }

    @Test
    fun `what the server has refused is not told to the next account`() = runTest {
        // They say the titles of what the one before had.
        download()
        with(modules) {
            val note = notesServer.add("Ideas", "Theirs").id
            val folder = bookmarksServer.addFolder("Later")
            val mark = bookmarksServer.add("https://example.org", "Example")
            notes.getNotes(ana).getOrThrow()
            bookmarks.getFolderHierarchy(ana).getOrThrow()
            bookmarks.getBookmarks(ana).getOrThrow()
            notes.saveDraft(ana, note, NoteDraft("Ideas", "Mine", ""), NoteDraft("Ideas", "Theirs", "")).getOrThrow()
            bookmarksServer.isOffline = true
            bookmarks.updateBookmark(ana, mark, UpdateBookmarkRequest(folders = listOf(folder))).getOrThrow()
            bookmarksServer.isOffline = false
            notesServer.change(note) { it.copy(readonly = true) }
            bookmarksServer.trashFolder(folder)
        }
        modules.koin.get<SyncAllPendingChangesUseCase>()()
        fun told() = modules.koin.get<NotesSyncManagerContract>().refusedChanges.value.size to
            modules.koin.get<BookmarksSyncManagerContract>().notices.value.size
        assertEquals(1 to 1, told())

        session.startSession(account("maria"), discardUnsentChanges = true).getOrThrow()

        assertEquals(0 to 0, told())
    }

    @Test
    fun `boards that cannot be deleted do not keep their ETags nor the other modules`() = runTest {
        // With the ETags still here, whoever signs in next would get a 304 and would see no boards.
        download()
        changeOffline()
        modules.deckDatabase.store.onWrite = { throw IllegalStateException("disk full") }

        session.startSession(account("maria"), discardUnsentChanges = true).getOrThrow()

        val kept = modules.kept()
        assertEquals(0, kept["Deck ETags"])
        assertEquals(listOf(0, 0, 0), listOf(kept["bookmarks"], kept["articles"], kept["notes"]))
    }
}

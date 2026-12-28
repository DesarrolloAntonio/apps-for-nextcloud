package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckServer
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookType
import com.desarrollodroide.nextcloudapps.data.tripbook.uuidV7
import com.desarrollodroide.nextcloudapps.domain.sync.NewsSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.OfflineModule
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.PollResponse
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateFolderRequest
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBillDraft
import com.desarrollodroide.nextcloudapps.model.cospend.CospendMember
import com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.Patch
import com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest
import com.desarrollodroide.nextcloudapps.model.deck.UpdateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.UpdateStackRequest
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflictResolution
import com.desarrollodroide.nextcloudapps.model.notes.NoteDraft
import com.desarrollodroide.nextcloudapps.model.tasks.NewTask
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillFields
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The session is closed with a request on its way. What comes then is of nobody: in the tables, whoever signs in next
 * would see it, and an ETag that is left would answer them with a 304 over an empty database.
 *
 * It is closed from inside the server, at each one of the requests of each thing that can be done. So whoever waits for
 * the server with a lock that signing out needs hangs here.
 */
class SignOutWhileWaitingTest {

    private val modules = RealModules()
    private val all = modules.koin.getAll<OfflineModule>()
    private val session = SessionUseCase(modules.accounts, all, clearWebViewCookies = {})

    /** Whoever has the session. */
    private lateinit var me: NextcloudAccount

    private var requests = 0
    private var onRequest: suspend () -> Unit = {}
    private var isOffline = false

    init {
        val count: suspend () -> Unit = {
            if (isOffline) throw RuntimeException("offline")
            requests++
            onRequest()
        }
        with(modules) {
            deckServer.listsHaveEtag = true
            // Also the ones that end in a 304 or are refused.
            deckServer.before = count
            newsServer.afterwards = count
            notesServer.before = { count() }
            bookmarksServer.afterwards = count
            cospendServer.afterwards = count
            tasksServer.before = { count() }
            tripbookServer.onPull = count
            tripbookServer.onPush = { count() }
        }
    }

    // ── What there is on the server. Each time something new, because it is changed and deleted below ──

    private val board = FakeDeckServer.SBoard(modules.deckServer.nextId(), "Home", "0082c9")
    private val todo = FakeDeckServer.SStack(modules.deckServer.nextId(), board.id, "To do", 0)
    private var note = 0
    private var mark = 0
    private var folder = 0
    private var card = 0
    private var otherBoard = 0
    private var otherList = 0
    private var label = 0
    private var comment = 0
    private var feedFolder = 0L
    private var feed = 0L
    private var times = 0

    init {
        with(modules) {
            deckServer.boards[board.id] = board
            deckServer.stacks[todo.id] = todo
            tripbookServer.add(TripbookType.PLACE, uuidV7(), "name" to JsonPrimitive("Hallstatt"))
            tasksServer.addList("home")
            tasksServer.put("home", "Clean")
            cospendServer.addProject("trip", CospendMember(1, "Ana"))
            val dinner = CospendBillFields("Dinner", amount = 30.0, payer = 1, payedFor = "1", timestamp = 9)
            cospendServer.add("trip", dinner)
            cospendServer.clock += 100
        }
    }

    private fun somethingNew() = with(modules) {
        times++
        note = notesServer.add("Note $times", "Text").id
        bookmarksServer.asked = 0
        folder = bookmarksServer.addFolder("Folder $times")
        mark = bookmarksServer.add("https://$times.example.org", "Mark $times", tags = setOf("tag$times"))
        with(deckServer) {
            otherBoard = nextId().also { boards[it] = FakeDeckServer.SBoard(it, "Board $times", "ff0000") }
            otherList = nextId().also { stacks[it] = FakeDeckServer.SStack(it, board.id, "List $times", times) }
            card = nextId().also { cards[it] = FakeDeckServer.SCard(it, todo.id, "Card $times", "") }
            label = nextId().also { labels[it] = FakeDeckServer.SLabel(it, board.id, "Label $times", "00ff00") }
            comment = nextId().also { comments[it] = FakeDeckServer.SComment(it, card, "Comment", null, now) }
            changes++
        }
        feedFolder = newsServer.addFolder("Folder $times")
        feed = newsServer.addFeed("https://$times.example.org/feed", feedFolder)
        newsServer.addArticle(feed)
    }

    // ── What every module does. A new one has to be here ──

    private val downloads = with(modules) {
        mapOf<String, suspend () -> Unit>(
            "notes" to { notes.getNotes(me).getOrThrow() },
            "bookmarks" to {
                val hash = bookmarks.getFolderHash(me, folderId = -1).getOrThrow()
                bookmarks.getBookmarks(me, limit = 1_000).getOrThrow()
                bookmarks.setPersistedRootHash(me, hash)
                bookmarks.getFolderHierarchy(me).getOrThrow()
                bookmarks.getTags(me).getOrThrow()
            },
            "deck" to {
                ManageBoardUseCase(boards, deckQueue).syncBoards(me).getOrThrow()
                stacks.getStacks(me, board.id).getOrThrow()
                stacks.fetchArchivedCards(board.id).getOrThrow()
                comments.getComments(me, card).getOrThrow()
            },
            "news" to {
                news.performInitialSync(me).getOrThrow()
                koin.get<NewsSyncManagerContract>().performFullSync(me.id, waitForInFlight = true).getOrThrow()
            },
            "tripbook" to { tripbookQueue.sync(me).getOrThrow() },
            "tasks" to { tasksQueue.sync(me).getOrThrow() },
            "cospend" to { cospendQueue.sync(me).getOrThrow() }
        )
    }

    /** Something to upload. Where the repository would upload it at once, without a connection. */
    private val changes = with(modules) {
        mapOf<String, suspend () -> Unit>(
            "notes" to {
                notes.saveDraft(me, noteId = null, NoteDraft("New", "Text", ""), opened = null).getOrThrow()
                notes.changeLocally(me, note, category = null, favorite = true).getOrThrow()
            },
            "bookmarks" to {
                bookmarksServer.isOffline = true
                val inside = bookmarks.createFolder(me, "New").getOrThrow().id
                bookmarks.createBookmark(me, "https://new$times.org", "New", folders = listOf(inside)).getOrThrow()
                bookmarks.updateBookmark(me, mark, UpdateBookmarkRequest(title = "Changed")).getOrThrow()
                bookmarks.renameTag(me, "tag$times", "other$times").getOrThrow()
                bookmarksServer.isOffline = false
            },
            "deck" to {
                isOffline = true
                val made = boards.createBoard(me, "New", "ff0000").getOrThrow().id
                val list = stacks.createStack(me, made, "New", 0).getOrThrow().id
                val written = cards.createCard(me, made, list, CreateCardRequest(title = "New")).getOrThrow().id
                comments.createComment(me, written, "New", null).getOrThrow()
                boards.createLabel(me, board.id, "New $times", "ff0000").getOrThrow()
                cards.cloneCard(me, board.id, todo.id, card).getOrThrow()
                cards.assignLabelToCard(me, board.id, todo.id, card, label).getOrThrow()
                cards.assignUserToCard(me, board.id, todo.id, card, "bob").getOrThrow()
                isOffline = false
            },
            "news" to {
                news.markItemRead(me, newsRoom.items.value.keys.last()).getOrThrow()
                news.markItemStarred(me, newsRoom.items.value.keys.last()).getOrThrow()
            },
            "tripbook" to { tripbook.savePlace(me, PlaceDraft(name = "Bled")) },
            "tasks" to { tasks.addTask(me, NewTask(tasksDao.lists.value.single().id, "Water")).getOrThrow() },
            "cospend" to {
                val taxi = CospendBillDraft(what = "Taxi", amount = 9.0, payerId = 1, owerIds = listOf(1))
                cospend.addBill(me, "trip", taxi)
            }
        )
    }

    @Test
    fun `no module keeps a download that is answered late and the next one brings everything`() = runTest {
        assertEquals(all.map { it.name }.toSet(), downloads.keys, "a new module has to be here")
        for ((module, download) in downloads) {
            closingTheSessionIn("the first download of $module", isFirst = true, operation = download)
            closingTheSessionIn("the download of $module", operation = download)
        }
    }

    @Test
    fun `no module keeps what comes back from an upload that is answered late`() = runTest {
        assertEquals(all.map { it.name }.toSet(), changes.keys, "a new module has to be here")
        for (module in all) {
            closingTheSessionIn("the upload of ${module.name}", changes.getValue(module.name)) {
                module.pushPending(me)
            }
        }
    }

    /** Between the download and what is done with it there is the queue, which asks for its own things. */
    @Test
    fun `the boards that wait for the queue are not kept`() = runTest {
        val sync = ManageBoardUseCase(modules.boards, modules.deckQueue)

        closingTheSessionIn("syncing with something waiting", changes.getValue("deck")) { sync.syncBoards(me) }
    }

    /** The rows of Deck do not say whose they are, and the queue of the account before may still be going up. */
    @Test
    fun `what the next one writes goes up once`() = runTest {
        val change = changes.getValue("deck")
        with(modules) {
            suspend fun download() {
                boards.mergeAndSaveBoards(boards.fetchBoardsFromServer(me).getOrThrow()).getOrThrow()
                stacks.getStacks(me, board.id).getOrThrow()
            }
            fun there() = with(deckServer) { listOf(boards, stacks, cards, labels, comments).map { it.size } }
            signIn("ana")
            somethingNew()
            download()
            change()
            val before = there()
            onRequest = {
                onRequest = {}
                // Not from the queue, which is of the session that is closed.
                this@runTest.launch {
                    session.logout()
                    signIn("maria")
                    download()
                    change()
                }.join()
            }
            runCatching { deckQueue.syncPendingOperations(me) }

            deckQueue.syncPendingOperations(me).getOrThrow()

            // The card has a copy.
            assertEquals(listOf(1, 1, 2, 1, 1), there().zip(before, Int::minus))
            assertEquals(0, deckQueue.getPendingSyncCount())
        }
    }

    // ── What each one does when it is asked for ──

    @Test
    fun `nothing that is done in Notes comes back`() = runTest {
        with(modules.notes) {
            closingTheSessionIn("opening") { getNote(me, note) }
            closingTheSessionIn("creating") { createNote(me, "New", "Text", "", favorite = false) }
            closingTheSessionIn("changing") {
                updateNote(me, note, title = null, "Other", category = null, favorite = null)
            }
            closingTheSessionIn("deleting") { deleteNote(me, note) }
            // The list says that it can be written.
            val isReadOnly: suspend () -> Unit = { modules.notesServer.change(note) { it.copy(readonly = true) } }
            closingTheSessionIn("deleting what cannot be", isReadOnly) { deleteNote(me, note) }
            closingTheSessionIn("changing what cannot be", isReadOnly) {
                updateNote(me, note, title = null, "Other", category = null, favorite = null)
            }
            val isGone: suspend () -> Unit = { inConflict(); modules.notesServer.remove(note) }
            for (resolution in NoteConflictResolution.entries) {
                closingTheSessionIn("$resolution", ::inConflict) { resolveConflict(me, note, resolution) }
                closingTheSessionIn("$resolution without it", isGone) { resolveConflict(me, note, resolution) }
            }
        }
    }

    private suspend fun inConflict() = with(modules) {
        val asItWas = NoteDraft("Note $times", "Text", "")
        notes.saveDraft(me, note, asItWas.copy(content = "Mine"), asItWas).getOrThrow()
        noteDao.markNoteConflict(note, "ana@https://c", "Text", "etag")
    }

    @Test
    fun `nothing that is done in Bookmarks comes back`() = runTest {
        with(modules.bookmarks) {
            closingTheSessionIn("creating") { createBookmark(me, "https://new$times.org", "New") }
            closingTheSessionIn("changing") { updateBookmark(me, mark, UpdateBookmarkRequest(title = "Other")) }
            closingTheSessionIn("moving") { updateBookmark(me, mark, UpdateBookmarkRequest(folders = listOf(folder))) }
            closingTheSessionIn("deleting") { deleteBookmark(me, mark) }
            closingTheSessionIn("creating a folder") { createFolder(me, "New $times") }
            closingTheSessionIn("changing a folder") { updateFolder(me, folder, UpdateFolderRequest(title = "Other")) }
            closingTheSessionIn("deleting a folder") { deleteFolder(me, folder) }
            closingTheSessionIn("renaming a tag") { renameTag(me, "tag$times", "other$times") }
            closingTheSessionIn("deleting a tag") { deleteTag(me, "tag$times") }
        }
    }

    @Test
    fun `nothing that is done in Deck comes back`() = runTest {
        with(modules) {
            closingTheSessionIn("creating a board") { boards.createBoard(me, "New", "ff0000") }
            closingTheSessionIn("changing a board") {
                boards.updateBoard(me, otherBoard, UpdateBoardRequest(title = "Other"))
            }
            closingTheSessionIn("deleting a board") { boards.deleteBoard(me, otherBoard) }
            closingTheSessionIn("opening a board") { boards.refreshBoard(me, board.id) }
            closingTheSessionIn("creating a label") { boards.createLabel(me, board.id, "New $times", "ff0000") }
            closingTheSessionIn("changing a label") {
                boards.updateLabel(me, board.id, label, "Other $times", "ff0000")
            }
            closingTheSessionIn("deleting a label") { boards.deleteLabel(me, board.id, label) }
            closingTheSessionIn("creating a list") { stacks.createStack(me, board.id, "New", 0) }
            closingTheSessionIn("changing a list") {
                stacks.updateStack(me, board.id, otherList, UpdateStackRequest(title = "Other"), onServer = null)
            }
            closingTheSessionIn("deleting a list") { stacks.deleteStack(me, board.id, otherList) }
        }
    }

    @Test
    fun `nothing that is done with a card comes back`() = runTest {
        with(modules) {
            closingTheSessionIn("creating") {
                cards.createCard(me, board.id, todo.id, CreateCardRequest(title = "New"))
            }
            closingTheSessionIn("copying") { cards.cloneCard(me, board.id, otherList, card) }
            closingTheSessionIn("changing") {
                cards.updateCard(me, board.id, todo.id, card, UpdateCardRequest(title = Patch.Set("Other")))
            }
            closingTheSessionIn("moving") { cards.reorderCard(me, board.id, todo.id, card, order = 0, otherList) }
            closingTheSessionIn("deleting") { cards.deleteCard(me, board.id, todo.id, card) }
            closingTheSessionIn("assigning") { cards.assignUserToCard(me, board.id, todo.id, card, "bob") }
            closingTheSessionIn("putting a label") { cards.assignLabelToCard(me, board.id, todo.id, card, label) }
            closingTheSessionIn("commenting") { comments.createComment(me, card, "New", null) }
            val hasComments: suspend () -> Unit = { comments.getComments(me, card).getOrThrow() }
            closingTheSessionIn("changing a comment", hasComments) {
                comments.updateComment(me, card, comment, "Other")
            }
            closingTheSessionIn("deleting a comment", hasComments) { comments.deleteComment(me, card, comment) }
        }
    }

    @Test
    fun `nothing that is done in News comes back`() = runTest {
        with(modules.news) {
            closingTheSessionIn("creating a folder") { createFolder(me, "New $times") }
            closingTheSessionIn("renaming a folder") { renameFolder(me, feedFolder, "Other $times") }
            closingTheSessionIn("deleting a folder") { deleteFolder(me, feedFolder) }
            closingTheSessionIn("adding a feed") { createFeed(me, "https://new$times.org", feedFolder) }
            closingTheSessionIn("moving a feed") { moveFeed(me, feed, folderId = null) }
            closingTheSessionIn("renaming a feed") { renameFeed(me, feed, "Other") }
            closingTheSessionIn("deleting a feed") { deleteFeed(me, feed) }
            closingTheSessionIn("the older articles", { modules.newsMemory.forgetDownload() }) { fetchOlderItems(me) }
        }
    }

    // ── How ──

    private suspend fun signIn(name: String) {
        me = modules.accounts
            .createAccountFromPollResponse(PollResponse("https://c", name, "p"), "https://c", ownsAppPassword = true)
        session.startSession(me).getOrThrow()
    }

    /** All of it together: the first one would hide the rest. */
    private val left = mutableListOf<String>()

    @AfterTest
    fun `nothing is left`() = assertEquals(emptyList(), left, left.joinToString("\n"))

    private suspend fun check(where: String, extra: Any) {
        if (extra in listOf(emptyMap<Any, Any>(), emptyList<Any>())) return
        left += "$where: $extra"
        all.forEach { it.clearLocalData() }
    }

    /** Does [operation] once for each of its requests, and closes the session in that one. */
    private suspend fun closingTheSessionIn(
        what: String,
        prepare: suspend () -> Unit = {},
        isFirst: Boolean = false,
        operation: suspend () -> Unit
    ) {
        var closedAt = 0
        do {
            closedAt++
            somethingNew()
            signIn("ana")
            if (!isFirst) {
                downloads.values.forEach { it() }
                val there = whatTheServersHave()
                check("before $what", modules.kept().filter { (table, rows) -> table in there && there[table] != rows })
            }
            prepare()

            var temporary = emptySet<Pair<String, Int>>()
            requests = 0
            onRequest = {
                if (requests == closedAt) {
                    temporary = temporaryIds()
                    session.logout()
                    // This one is answered. For the next ones there is nobody to sign them.
                    isOffline = true
                }
            }
            try {
                operation()
            } catch (e: Exception) {
                // Nobody waits for it any more.
                if (requests < closedAt) throw e
            }
            onRequest = {}
            isOffline = false
            val isClosed = requests >= closedAt
            if (isClosed) {
                val where = "$what, closed at request $closedAt"
                check("$where, ids", temporary.filter { (kind, id) -> UploadedIds.of(kind, id) != null })
                check(where, modules.kept().filterValues { it != 0 })
            } else {
                session.logout()
            }
        } while (isClosed)
        assertTrue(closedAt > 1, "$what does not ask the server for anything")
    }

    /** What would be missing if something was left from the time before. */
    private fun whatTheServersHave(): Map<String, Int> = with(modules) {
        mapOf(
            "notes" to notesServer.all().size,
            "bookmarks" to bookmarksServer.liveMarks().size,
            "bookmark folders" to bookmarksServer.liveFolders().size,
            "bookmark tags" to bookmarksServer.tags().size,
            "boards" to deckServer.boards.values.count { it.deletedAt == 0 },
            "stacks" to deckServer.stacks.values.count { !it.deleted && deckServer.boards[it.boardId]?.deletedAt == 0 },
            "cards" to
                deckServer.cards.values.count { deckServer.isVisible(it) && deckServer.boardOf(it).id == board.id },
            "feeds" to newsServer.visibleFeeds().size,
            "articles" to newsServer.visibleArticles().size,
            "task lists" to 1,
            "tasks" to tasksServer.files("home").size,
            "places" to tripbookServer.rows.values.count { !it.deleted },
            "projects" to cospendServer.projects.size,
            "expenses" to cospendServer.projects.values.sumOf { it.bills.size }
        )
    }

    private fun temporaryIds(): Set<Pair<String, Int>> = with(modules) {
        val deck = deckDatabase.store
        val inDeck = deck.boards.keys + deck.stacks.keys + deck.cards.keys + deck.labels.keys + deck.comments.keys
        val ids = inDeck.map { UploadedIds.DECK to it } +
            noteDao.stored.map { UploadedIds.NOTES to it.id } +
            bookmarkDao.stored.map { UploadedIds.BOOKMARKS to it.id } +
            bookmarkFolderDao.stored.map { UploadedIds.BOOKMARK_FOLDERS to it.id }
        ids.filter { (_, id) -> id < 0 }.toSet()
    }
}

package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.cospend.CospendRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.cospend.CospendSyncManager
import com.desarrollodroide.nextcloudapps.data.cospend.FakeCospendServer
import com.desarrollodroide.nextcloudapps.data.cospend.FakeCospendStore
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.BookmarksRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.FakeBookmarkDao
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.FakeBookmarkFolderDao
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.FakeBookmarkTagDao
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.FakeBookmarksServer
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckDatabase
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckServer
import com.desarrollodroide.nextcloudapps.data.repository.deck.StubActivityApi
import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.card.CardRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.comment.CommentRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.stack.StackRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.news.FakeNewsRoom
import com.desarrollodroide.nextcloudapps.data.repository.news.FakeNewsServer
import com.desarrollodroide.nextcloudapps.data.repository.news.NewsRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.notes.FakeNoteDao
import com.desarrollodroide.nextcloudapps.data.repository.notes.NotesRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.tasks.FakeTasksDao
import com.desarrollodroide.nextcloudapps.data.repository.tasks.FakeTasksServer
import com.desarrollodroide.nextcloudapps.data.repository.tasks.TaskListsRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.tasks.TasksRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.tripbook.FakeTripbookDao
import com.desarrollodroide.nextcloudapps.data.tripbook.FakeTripbookServer
import com.desarrollodroide.nextcloudapps.data.tripbook.FakeTripbookStore
import com.desarrollodroide.nextcloudapps.data.tripbook.PlacePhotoUploader
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookSyncManager
import com.desarrollodroide.nextcloudapps.data.tripbook.testFiles
import com.desarrollodroide.nextcloudapps.domain.di.nextcloudDomainModule
import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.domain.repository.cospend.CospendRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.repository.notes.NotesRepository
import com.desarrollodroide.nextcloudapps.domain.repository.tasks.TaskListsRepository
import com.desarrollodroide.nextcloudapps.domain.repository.tasks.TasksRepository
import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.TripbookRepository
import com.desarrollodroide.nextcloudapps.domain.sync.BookmarksSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.CospendSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.NewsSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.NotesSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.SyncManager
import com.desarrollodroide.nextcloudapps.domain.sync.TasksSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.TripbookSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.PlatformAccountData
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.Dispatchers
import org.koin.dsl.koinApplication
import org.koin.dsl.module

/** Every module with its real code. Only the servers and the tables are of the test. */
internal class RealModules {

    val notesServer = FakeNotesServer(lastId = 50_000)
    val noteDao = FakeNoteDao()
    private val notesGuard = SignOutGuard()
    val notes = NotesRepositoryImpl(notesServer, noteDao, notesGuard)

    val bookmarksServer = FakeBookmarksServer()
    val bookmarkDao = FakeBookmarkDao()
    val bookmarkFolderDao = FakeBookmarkFolderDao()
    val bookmarkTagDao = FakeBookmarkTagDao()
    val bookmarksSettings = MapSettings()
    private val bookmarksGuard = SignOutGuard()
    val bookmarks = BookmarksRepositoryImpl(
        bookmarksServer, bookmarkDao, bookmarkFolderDao, bookmarkTagDao, bookmarksSettings, bookmarksGuard
    )

    val deckServer = FakeDeckServer()
    val deckDatabase = FakeDeckDatabase()
    val deckSettings = MapSettings()
    private val deckGuard = SignOutGuard()
    val boards =
        BoardRepositoryImpl(deckServer, StubActivityApi(), deckDatabase, deckSettings, deckGuard, { it() }) { 0 }
    val stacks = StackRepositoryImpl(deckServer, deckDatabase, deckSettings, deckGuard, { it() })
    val cards = CardRepositoryImpl(deckServer, deckDatabase, stacks, deckGuard, { it() }) { 0 }
    val comments = CommentRepositoryImpl(deckServer, deckDatabase, deckGuard, { it() })
    val deckQueue = DeckSyncManager(deckServer, deckServer, boards, stacks, cards, comments, deckGuard)

    val newsServer = FakeNewsServer()
    val newsRoom = FakeNewsRoom()
    val newsMemory = NewsSyncMemory(MapSettings())
    val news = NewsRepositoryImpl(newsServer, newsRoom.itemDao, newsRoom.feedDao, newsRoom.folderDao, newsMemory)

    val tripbookServer = FakeTripbookServer()
    val tripbookDao = FakeTripbookDao()
    val tripbookStore = FakeTripbookStore(tripbookDao)
    private val tripbookFiles = testFiles()
    val tripbook = TripbookRepositoryImpl(tripbookStore, tripbookDao, tripbookServer, tripbookFiles)
    val tripbookQueue = TripbookSyncManager(
        tripbookServer, tripbookStore, tripbookDao,
        PlacePhotoUploader(tripbookServer, tripbookStore, tripbookDao, tripbookFiles)
    )

    val tasksServer = FakeTasksServer()
    val tasksDao = FakeTasksDao()
    private val tasksGuard = SignOutGuard()
    val tasks = TasksRepositoryImpl(tasksDao)
    val tasksQueue = TasksSyncManager(tasksServer, tasksDao, tasksGuard)

    val cospendServer = FakeCospendServer()
    val cospendStore = FakeCospendStore()
    val cospend = CospendRepositoryImpl(cospendStore)
    val cospendQueue = CospendSyncManager(cospendServer, cospendStore)

    val accounts =
        AuthRepositoryImpl(NobodyAsks, SettingsInMemory(), NextcloudNetworkSession(), Dispatchers.Unconfined)

    /** Put together as in the app: a module that is not registered there is missing here too. */
    val koin = koinApplication {
        modules(
            nextcloudDomainModule,
            module {
                single<AuthRepository> { accounts }
                single { PlatformAccountData {} }
                single<NotesRepository> { notes }
                single<NotesSyncManagerContract> { NotesSyncManager(notesServer, noteDao, notesGuard) }
                single<BookmarksRepository> { bookmarks }
                single<BookmarksSyncManagerContract> {
                    BookmarksSyncManager(
                        bookmarksServer, bookmarkDao, bookmarkFolderDao, bookmarkTagDao, bookmarksGuard
                    )
                }
                single<BoardRepository> { boards }
                single<StackRepository> { stacks }
                single<SyncManager> { deckQueue }
                single<NewsRepository> { news }
                single<NewsSyncManagerContract> {
                    NewsSyncManager(newsServer, newsRoom.itemDao, newsRoom.feedDao, newsRoom.folderDao, newsMemory)
                }
                single<TripbookRepository> { tripbook }
                single<TripbookSyncManagerContract> { tripbookQueue }
                single<TasksRepository> { tasks }
                single<TaskListsRepository> {
                    TaskListsRepositoryImpl(tasksServer, tasksServer, tasksDao, tasksGuard)
                }
                single<TasksSyncManagerContract> { tasksQueue }
                single<CospendRepository> { cospend }
                single<CospendSyncManagerContract> { cospendQueue }
            }
        )
    }.koin

    /** How many rows are in each table, and how many things are known about the server. */
    fun kept(): Map<String, Int> {
        val deck = deckDatabase.store
        return mapOf(
            "bookmarks" to bookmarkDao.stored.size, "bookmark folders" to bookmarkFolderDao.stored.size,
            "bookmark tags" to bookmarkTagDao.stored.size, "bookmark hashes" to bookmarksSettings.keys.size,
            "boards" to deck.boards.size, "stacks" to deck.stacks.size, "cards" to deck.cards.size,
            "card copies" to deck.cloneOps.size, "Deck ETags" to deckSettings.keys.size,
            "news folders" to newsRoom.folders.value.size, "feeds" to newsRoom.feeds.value.size,
            "articles" to newsRoom.items.value.size, "whether News is whole" to if (newsMemory.hasAllArticles) 1 else 0,
            "stars to check" to newsMemory.starsToCheck.size + newsMemory.starsOnlyHere.size,
            "notes" to noteDao.stored.size,
            "tasks" to tasksDao.tasks.value.size, "task lists" to tasksDao.lists.value.size,
            "task accounts" to tasksDao.accounts.size,
            "places" to tripbookStore.data.value.rows.size, "place changes" to tripbookStore.data.value.entries.size,
            "Tripbook cursor" to listOfNotNull(tripbookStore.data.value.state).size,
            "photo uploads" to tripbookDao.uploads.value.size, "routes" to tripbookDao.routes.value.size,
            "trip downloads" to tripbookDao.downloads.value.size, "trip photos" to tripbookDao.offlinePhotos.value.size,
            "who the user is in Cospend" to listOfNotNull(cospendStore.account).size,
            "projects" to cospendStore.projects.size, "expenses" to cospendStore.bills.size,
            "expense changes" to cospendStore.entries.size
        )
    }
}

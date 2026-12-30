package com.desarrollodroide.nextcloudapps.data.di

import com.desarrollodroide.nextcloudapps.data.cospend.CospendRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.cospend.CospendStore
import com.desarrollodroide.nextcloudapps.data.cospend.CospendSyncManager
import com.desarrollodroide.nextcloudapps.data.cospend.RoomCospendStore
import com.desarrollodroide.nextcloudapps.data.database.di.cospendDatabaseModule
import com.desarrollodroide.nextcloudapps.data.database.di.tripbookDatabaseModule
import com.desarrollodroide.nextcloudapps.data.tripbook.PlacePhotoUploader
import com.desarrollodroide.nextcloudapps.data.tripbook.RoomTripbookStore
import com.desarrollodroide.nextcloudapps.data.tripbook.TripDownloadsRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookFiles
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookOnlineRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookPreferencesRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookStore
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookSyncManager
import com.desarrollodroide.nextcloudapps.domain.repository.cospend.CospendRepository
import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.TripDownloadsRepository
import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.TripbookOnlineRepository
import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.TripbookPreferencesRepository
import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.TripbookRepository
import com.desarrollodroide.nextcloudapps.domain.sync.CospendSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.TripbookSyncManagerContract
import com.desarrollodroide.nextcloudapps.network.di.cospend.cospendNetworkModule
import com.desarrollodroide.nextcloudapps.network.di.tripbook.tripbookNetworkModule
import com.desarrollodroide.nextcloudapps.data.database.di.bookmarksDatabaseModule
import com.desarrollodroide.nextcloudapps.data.database.di.deckDatabaseModule
import com.desarrollodroide.nextcloudapps.data.database.di.newsDatabaseModule
import com.desarrollodroide.nextcloudapps.data.database.di.notesDatabaseModule
import com.desarrollodroide.nextcloudapps.data.database.di.tasksDatabaseModule
import com.desarrollodroide.nextcloudapps.data.repository.tasks.TaskListsRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.tasks.TasksPreferencesRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.tasks.TasksRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
import com.desarrollodroide.nextcloudapps.data.sync.TasksSyncManager
import com.desarrollodroide.nextcloudapps.domain.repository.tasks.TaskListsRepository
import com.desarrollodroide.nextcloudapps.domain.repository.tasks.TasksPreferencesRepository
import com.desarrollodroide.nextcloudapps.domain.repository.tasks.TasksRepository
import com.desarrollodroide.nextcloudapps.domain.sync.TasksSyncManagerContract
import com.desarrollodroide.nextcloudapps.network.di.tasks.tasksNetworkModule
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepositoryImpl
import com.desarrollodroide.nextcloudapps.domain.repository.deck.DeckPreferencesRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.DeckPreferencesRepositoryImpl
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepositoryImpl
import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.card.CardRepositoryImpl
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.stack.StackRepositoryImpl
import com.desarrollodroide.nextcloudapps.domain.repository.deck.comment.CommentRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.comment.CommentRepositoryImpl
import com.desarrollodroide.nextcloudapps.domain.repository.deck.attachment.AttachmentRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.attachment.AttachmentRepositoryImpl
import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.BookmarksRepositoryImpl
import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsPreferencesRepository
import com.desarrollodroide.nextcloudapps.data.repository.news.NewsPreferencesRepositoryImpl
import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.data.repository.news.NewsRepositoryImpl
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.SettingsRepository
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.SettingsRepositoryImpl
import com.desarrollodroide.nextcloudapps.domain.repository.UserRepository
import com.desarrollodroide.nextcloudapps.data.repository.UserRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.security.SecureSettings
import com.desarrollodroide.nextcloudapps.data.security.createSecureSettings
import com.desarrollodroide.nextcloudapps.domain.sync.SyncManager
import com.desarrollodroide.nextcloudapps.data.sync.DeckSyncManager
import com.desarrollodroide.nextcloudapps.data.sync.NewsSyncManager
import com.desarrollodroide.nextcloudapps.data.sync.NewsSyncMemory
import com.desarrollodroide.nextcloudapps.domain.sync.NewsSyncManagerContract
import com.desarrollodroide.nextcloudapps.data.sync.NotesSyncManager
import com.desarrollodroide.nextcloudapps.domain.sync.NotesSyncManagerContract
import com.desarrollodroide.nextcloudapps.data.sync.BookmarksSyncManager
import com.desarrollodroide.nextcloudapps.domain.sync.BookmarksSyncManagerContract
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.authNetworkModule
import com.desarrollodroide.nextcloudapps.network.di.deck.deckNetworkModule
import com.desarrollodroide.nextcloudapps.network.di.bookmarks.bookmarksNetworkModule
import com.desarrollodroide.nextcloudapps.network.di.news.newsNetworkModule
import com.desarrollodroide.nextcloudapps.domain.repository.notes.NotesRepository
import com.desarrollodroide.nextcloudapps.data.repository.notes.NotesRepositoryImpl
import com.desarrollodroide.nextcloudapps.network.di.notes.notesNetworkModule
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.networkModule
import com.russhwolf.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import org.koin.core.qualifier.named
import org.koin.dsl.module

val dataModule = module {
    includes(
        networkModule,
        authNetworkModule,
        deckNetworkModule,
        bookmarksNetworkModule,
        newsNetworkModule,
        notesNetworkModule,
        tripbookNetworkModule,
        tasksNetworkModule,
        cospendNetworkModule,
        deckDatabaseModule,
        newsDatabaseModule,
        bookmarksDatabaseModule,
        notesDatabaseModule,
        tripbookDatabaseModule,
        tasksDatabaseModule,
        cospendDatabaseModule
    )

    single<Settings> {
        Settings()
    }

    single<SecureSettings> {
        createSecureSettings()
    }

    single<AuthRepository> {
        AuthRepositoryImpl(
            authApi = get(),
            secureSettings = get(),
            networkSession = get(),
            ioDispatcher = Dispatchers.IO
        )
    }
    
    single<SettingsRepository> {
        SettingsRepositoryImpl(
            settings = get()
        )
    }

    // One for each module, the same for everything in it that saves what the server sends.
    for (module in listOf("bookmarks", "deck", "notes", "tasks")) single(named(module)) { SignOutGuard() }

    single<SyncManager> {
        DeckSyncManager(
            deckApi = get(),
            commentsApi = get(),
            boardRepository = get(),
            stackRepository = get(),
            cardRepository = get(),
            commentRepository = get(),
            signOutGuard = get(named("deck"))
        )
    }
    
    single<BoardRepository> {
        BoardRepositoryImpl(
            deckApi = get(),
            activityApi = get(),
            database = get(),
            settings = get(),
            signOutGuard = get(named("deck"))
        )
    }
    
    single<CardRepository> {
        CardRepositoryImpl(
            deckApi = get(),
            database = get(),
            stackRepository = get(),
            signOutGuard = get(named("deck"))
        )
    }
    
    single<StackRepository> {
        StackRepositoryImpl(
            deckApi = get(),
            database = get(),
            settings = get(),
            signOutGuard = get(named("deck"))
        )
    }
    
    single<CommentRepository> {
        CommentRepositoryImpl(
            commentsApi = get(),
            database = get(),
            signOutGuard = get(named("deck"))
        )
    }
    
    single<AttachmentRepository> {
        AttachmentRepositoryImpl(
            attachmentsApi = get(),
            database = get(),
            signOutGuard = get(named("deck"))
        )
    }
    
    single<DeckPreferencesRepository> {
        DeckPreferencesRepositoryImpl(
            settings = get()
        )
    }
    
    single<BookmarksRepository> {
        BookmarksRepositoryImpl(
            bookmarksApi = get(),
            bookmarkDao = get(),
            bookmarkFolderDao = get(),
            bookmarkTagDao = get(),
            settings = get(),
            signOutGuard = get(named("bookmarks"))
        )
    }

    single<NotesRepository> {
        NotesRepositoryImpl(
            notesApi = get(),
            noteDao = get(),
            signOutGuard = get(named("notes"))
        )
    }

    single<TasksRepository> {
        TasksRepositoryImpl(tasksDao = get())
    }

    single<TaskListsRepository> {
        TaskListsRepositoryImpl(
            tasksApi = get(),
            listsApi = get(),
            tasksDao = get(),
            signOutGuard = get(named("tasks"))
        )
    }

    single<UserRepository> {
        UserRepositoryImpl(
            userApi = get()
        )
    }

    single { NewsSyncMemory(settings = get()) }

    single<NewsRepository> {
        NewsRepositoryImpl(
            newsApi = get(),
            newsItemDao = get(),
            newsFeedDao = get(),
            newsFolderDao = get(),
            memory = get()
        )
    }

    single<NewsPreferencesRepository> {
        NewsPreferencesRepositoryImpl(
            settings = get()
        )
    }

    single<NewsSyncManagerContract> {
        NewsSyncManager(
            newsApi = get(),
            newsItemDao = get(),
            newsFeedDao = get(),
            newsFolderDao = get(),
            memory = get()
        )
    }

    single<NotesSyncManagerContract> {
        NotesSyncManager(
            notesApi = get(),
            noteDao = get(),
            signOutGuard = get(named("notes"))
        )
    }

    single<TasksSyncManagerContract> {
        TasksSyncManager(
            tasksApi = get(),
            tasksDao = get(),
            signOutGuard = get(named("tasks"))
        )
    }

    single<BookmarksSyncManagerContract> {
        BookmarksSyncManager(
            bookmarksApi = get(),
            bookmarkDao = get(),
            bookmarkFolderDao = get(),
            bookmarkTagDao = get(),
            signOutGuard = get(named("bookmarks"))
        )
    }

    single<TripbookStore> { RoomTripbookStore(database = get()) }

    single<TripbookRepository> {
        TripbookRepositoryImpl(store = get(), dao = get(), api = get(), files = get(), maps = getOrNull(),
            // Asked for when it is needed: the downloads need this one.
            stopDownloads = { get<TripDownloadsRepository>().stopAll() }
        )
    }

    single<TripbookSyncManagerContract> {
        TripbookSyncManager(api = get(), store = get(), dao = get(), photos = get())
    }

    single { TripbookFiles() }

    single { PlacePhotoUploader(api = get(), store = get(), dao = get(), files = get()) }

    single<TripbookOnlineRepository> { TripbookOnlineRepositoryImpl(api = get(), sync = get(), store = get()) }

    single<TasksPreferencesRepository> { TasksPreferencesRepositoryImpl(settings = get()) }

    single<TripbookPreferencesRepository> { TripbookPreferencesRepositoryImpl(settings = get()) }

    single<TripDownloadsRepository> {
        TripDownloadsRepositoryImpl(api = get(), trips = get(), dao = get(), files = get(), maps = getOrNull())
    }

    single<CospendStore> { RoomCospendStore(database = get()) }

    single<CospendRepository> { CospendRepositoryImpl(store = get()) }

    single<CospendSyncManagerContract> { CospendSyncManager(api = get(), store = get()) }
}

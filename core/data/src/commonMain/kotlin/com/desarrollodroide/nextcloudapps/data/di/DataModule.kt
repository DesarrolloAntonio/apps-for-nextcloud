package com.desarrollodroide.nextcloudapps.data.di

import com.desarrollodroide.nextcloudapps.common.di.commonModule
import com.desarrollodroide.nextcloudapps.data.database.di.bookmarksDatabaseModule
import com.desarrollodroide.nextcloudapps.data.database.di.databaseModule
import com.desarrollodroide.nextcloudapps.data.database.di.newsDatabaseModule
import com.desarrollodroide.nextcloudapps.data.database.di.notesDatabaseModule
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.DeckPreferencesRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.DeckPreferencesRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.card.CardRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.stack.StackRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.comment.CommentRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.comment.CommentRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.attachment.AttachmentRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.attachment.AttachmentRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.BookmarksRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.news.NewsPreferencesRepository
import com.desarrollodroide.nextcloudapps.data.repository.news.NewsPreferencesRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.data.repository.news.NewsRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.SettingsRepository
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.SettingsRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.UserRepository
import com.desarrollodroide.nextcloudapps.data.repository.UserRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.security.SecureSettings
import com.desarrollodroide.nextcloudapps.data.security.createSecureSettings
import com.desarrollodroide.nextcloudapps.data.sync.SyncManager
import com.desarrollodroide.nextcloudapps.data.sync.DeckSyncManager
import com.desarrollodroide.nextcloudapps.data.sync.NewsSyncManager
import com.desarrollodroide.nextcloudapps.data.sync.NewsSyncManagerContract
import com.desarrollodroide.nextcloudapps.data.sync.NotesSyncManager
import com.desarrollodroide.nextcloudapps.data.sync.NotesSyncManagerContract
import com.desarrollodroide.nextcloudapps.data.sync.BookmarksSyncManager
import com.desarrollodroide.nextcloudapps.data.sync.BookmarksSyncManagerContract
import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.authNetworkModule
import com.desarrollodroide.nextcloudapps.network.di.deck.deckNetworkModule
import com.desarrollodroide.nextcloudapps.network.di.bookmarks.bookmarksNetworkModule
import com.desarrollodroide.nextcloudapps.network.di.maps.mapsNetworkModule
import com.desarrollodroide.nextcloudapps.network.di.news.newsNetworkModule
import com.desarrollodroide.nextcloudapps.data.repository.maps.MapsRepository
import com.desarrollodroide.nextcloudapps.data.repository.maps.MapsRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.notes.NotesRepository
import com.desarrollodroide.nextcloudapps.data.repository.notes.NotesRepositoryImpl
import com.desarrollodroide.nextcloudapps.network.di.notes.notesNetworkModule
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.networkModule
import com.russhwolf.settings.Settings
import org.koin.core.qualifier.named
import org.koin.dsl.module

val dataModule = module {
    includes(
        commonModule,
        networkModule,
        authNetworkModule,
        deckNetworkModule,
        bookmarksNetworkModule,
        mapsNetworkModule,
        newsNetworkModule,
        notesNetworkModule,
        databaseModule,
        newsDatabaseModule,
        bookmarksDatabaseModule,
        notesDatabaseModule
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
            ioDispatcher = get(named("IO"))
        )
    }
    
    single<SettingsRepository> {
        SettingsRepositoryImpl(
            settings = get()
        )
    }

    single<SyncManager> {
        DeckSyncManager(
            deckApi = get(),
            commentsApi = get(),
            boardRepository = get(),
            stackRepository = get(),
            cardRepository = get(),
            commentRepository = get()
        )
    }
    
    single<BoardRepository> {
        BoardRepositoryImpl(
            deckApi = get(),
            activityApi = get(),
            database = get(),
            settings = get()
        )
    }
    
    single<CardRepository> {
        CardRepositoryImpl(
            deckApi = get(),
            database = get()
        )
    }
    
    single<StackRepository> {
        StackRepositoryImpl(
            deckApi = get(),
            database = get(),
            settings = get()
        )
    }
    
    single<CommentRepository> {
        CommentRepositoryImpl(
            commentsApi = get(),
            commentDao = get<DeckDatabase>().commentDao()
        )
    }
    
    single<AttachmentRepository> {
        AttachmentRepositoryImpl(
            attachmentsApi = get(),
            database = get()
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
            settings = get()
        )
    }

    single<MapsRepository> {
        MapsRepositoryImpl(
            mapsApi = get()
        )
    }

    single<NotesRepository> {
        NotesRepositoryImpl(
            notesApi = get(),
            noteDao = get()
        )
    }

    single<UserRepository> {
        UserRepositoryImpl(
            userApi = get()
        )
    }

    single<NewsRepository> {
        NewsRepositoryImpl(
            newsApi = get(),
            newsItemDao = get(),
            newsFeedDao = get(),
            newsFolderDao = get()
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
            newsFolderDao = get()
        )
    }

    single<NotesSyncManagerContract> {
        NotesSyncManager(
            notesApi = get(),
            noteDao = get()
        )
    }

    single<BookmarksSyncManagerContract> {
        BookmarksSyncManager(
            bookmarksApi = get(),
            bookmarkDao = get(),
            bookmarkFolderDao = get(),
            bookmarkTagDao = get()
        )
    }
}

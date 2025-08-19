package com.nextcloud.apps.bookmarks.di

import com.nextcloud.apps.bookmarks.ui.AddEditBookmarkViewModel
import com.nextcloud.apps.bookmarks.ui.BookmarksViewModel
import com.nextcloud.apps.data.repository.BookmarksRepository
import com.nextcloud.apps.data.repository.BookmarksRepositoryImpl
import com.nextcloud.apps.network.api.NextcloudBookmarksApi
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.androidx.viewmodel.dsl.viewModelOf
import org.koin.core.module.Module
import org.koin.dsl.module

val bookmarksModule: Module = module {
    
    // API
    single { NextcloudBookmarksApi(get()) }
    
    // Repository
    single<BookmarksRepository> { 
        BookmarksRepositoryImpl(
            bookmarksApi = get()
        )
    }
    
    // ViewModels
    viewModelOf(::BookmarksViewModel)
    viewModel { params ->
        AddEditBookmarkViewModel(
            savedStateHandle = params.get(),
            repository = get(),
            account = get()
        )
    }
}

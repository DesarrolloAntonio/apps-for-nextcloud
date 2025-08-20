package com.desarrollodroide.nextcloudapps.bookmarks.di

import com.desarrollodroide.nextcloudapps.bookmarks.ui.AddEditBookmarkViewModel
import com.desarrollodroide.nextcloudapps.bookmarks.ui.BookmarksViewModel
import com.desarrollodroide.nextcloudapps.data.repository.BookmarksRepository
import com.desarrollodroide.nextcloudapps.data.repository.BookmarksRepositoryImpl
import com.desarrollodroide.nextcloudapps.network.ktor.api.NextcloudBookmarksApi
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

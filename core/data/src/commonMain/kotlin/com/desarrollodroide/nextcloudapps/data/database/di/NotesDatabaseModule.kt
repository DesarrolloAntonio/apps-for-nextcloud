package com.desarrollodroide.nextcloudapps.data.database.di

import com.desarrollodroide.nextcloudapps.data.database.NotesDatabase
import com.desarrollodroide.nextcloudapps.data.database.openNotesDatabase
import org.koin.dsl.module

val notesDatabaseModule = module {
    single<NotesDatabase> { openNotesDatabase() }

    single { get<NotesDatabase>().noteDao() }
}

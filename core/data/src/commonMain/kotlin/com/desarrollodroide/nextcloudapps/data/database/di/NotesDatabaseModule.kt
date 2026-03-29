package com.desarrollodroide.nextcloudapps.data.database.di

import com.desarrollodroide.nextcloudapps.data.database.NotesDatabase
import com.desarrollodroide.nextcloudapps.data.database.getNotesDatabaseBuilder
import com.desarrollodroide.nextcloudapps.data.database.getNotesRoomDatabase
import org.koin.dsl.module

val notesDatabaseModule = module {
    single<NotesDatabase> {
        getNotesRoomDatabase(getNotesDatabaseBuilder())
    }

    single { get<NotesDatabase>().noteDao() }
}

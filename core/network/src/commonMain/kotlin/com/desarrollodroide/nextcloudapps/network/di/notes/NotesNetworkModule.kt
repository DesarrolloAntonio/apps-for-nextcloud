package com.desarrollodroide.nextcloudapps.network.di.notes

import com.desarrollodroide.nextcloudapps.network.api.notes.NotesApi
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.NEXTCLOUD_CLIENT
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.desarrollodroide.nextcloudapps.network.ktor.api.notes.KtorNotesApi
import org.koin.core.qualifier.named
import org.koin.dsl.module

val notesNetworkModule = module {
    single<NotesApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorNotesApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = { networkSession.requireSession() },
            json = get()
        )
    }
}

package com.desarrollodroide.nextcloudapps.network.di.tasks

import com.desarrollodroide.nextcloudapps.network.api.tasks.TaskListsApi
import com.desarrollodroide.nextcloudapps.network.api.tasks.TasksApi
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.DAV_CLIENT
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.desarrollodroide.nextcloudapps.network.ktor.api.tasks.KtorTaskListsApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.tasks.KtorTasksApi
import org.koin.core.qualifier.named
import org.koin.dsl.module

val tasksNetworkModule = module {
    single<TasksApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorTasksApi(
            httpClient = get(named(DAV_CLIENT)),
            sessionProvider = { networkSession.requireSession() }
        )
    }

    single<TaskListsApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorTaskListsApi(
            httpClient = get(named(DAV_CLIENT)),
            sessionProvider = { networkSession.requireSession() }
        )
    }
}

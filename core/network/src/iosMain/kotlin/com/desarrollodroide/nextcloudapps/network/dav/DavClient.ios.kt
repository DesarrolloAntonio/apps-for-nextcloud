package com.desarrollodroide.nextcloudapps.network.dav

import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import io.ktor.client.HttpClient

/** The shared client already tells [session]. */
internal actual fun createDavClient(httpClient: HttpClient, session: NextcloudNetworkSession): DavClient =
    KtorDavClient(httpClient)

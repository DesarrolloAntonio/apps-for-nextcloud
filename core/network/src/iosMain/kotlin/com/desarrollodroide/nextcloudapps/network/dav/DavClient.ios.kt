package com.desarrollodroide.nextcloudapps.network.dav

import io.ktor.client.HttpClient

internal actual fun createDavClient(httpClient: HttpClient): DavClient = KtorDavClient(httpClient)
